package io.github.dfa1.rocksdbffm.micrometer;

import io.github.dfa1.rocksdbffm.BlockBasedTableOptions;
import io.github.dfa1.rocksdbffm.FilterPolicy;
import io.github.dfa1.rocksdbffm.FlushOptions;
import io.github.dfa1.rocksdbffm.LRUCache;
import io.github.dfa1.rocksdbffm.MemorySize;
import io.github.dfa1.rocksdbffm.Options;
import io.github.dfa1.rocksdbffm.PerfContext;
import io.github.dfa1.rocksdbffm.PerfLevel;
import io.github.dfa1.rocksdbffm.PerfMetric;
import io.github.dfa1.rocksdbffm.ReadBatch;
import io.github.dfa1.rocksdbffm.ReadOptions;
import io.github.dfa1.rocksdbffm.ReadWriteDB;
import io.github.dfa1.rocksdbffm.RocksDB;
import io.github.dfa1.rocksdbffm.SliceTransform;
import io.github.dfa1.rocksdbffm.TickerType;
import io.github.dfa1.rocksdbffm.workload.Dataset;
import io.micrometer.core.instrument.FunctionCounter;
import io.micrometer.core.instrument.Meter;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SplittableRandom;
import java.util.TreeMap;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.assertj.core.api.Assertions.assertThat;

/// Can Micrometer explain what a query did? Each test runs one query shape against a [Dataset] that is much larger
/// than the block cache, takes the delta of every RocksDB ticker across the query, and asserts the fingerprint that
/// shape should leave: which counters move, and by roughly how much. Each delta is also printed (`QUERY ...` lines in
/// the failsafe output), so a run doubles as a field guide to reading the meters.
///
/// The last test shows the limit: tickers are database-wide, so a concurrent workload pollutes the delta, while
/// [PerfContext], per thread, still attributes the work to the query that did it.
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class QueryInsightIntegrationTest {

    private static final int KEYS_PER_PREFIX = 100;
    private static final int VALUE_SIZE = 200;
    private static final int LOOKUPS = 1_000;

    private final Dataset dataset = Dataset.builder()
            .numKeys(100_000)
            .keySize(24)
            .valueSize(VALUE_SIZE)
            .compressionRatio(1.0)
            .keysPerPrefix(KEYS_PER_PREFIX)
            .order(Dataset.Order.RANDOM)
            .build();

    private SimpleMeterRegistry registry;
    private LRUCache cache;
    private Options options;
    private ReadWriteDB db;
    private RocksDBMetrics metrics;

    /// 1 MB of block cache for about 20 MB of data, bloom filters with whole-key and prefix entries, small memtables
    /// so the random fill spreads over several levels.
    @BeforeAll
    void openAndLoad(@TempDir Path dir) {
        registry = new SimpleMeterRegistry();
        cache = LRUCache.newLRUCache(MemorySize.ofMB(1));
        // the table factory copies these options, so they can be closed once set
        try (var table = BlockBasedTableOptions.newBlockBasedConfig()
                .setBlockCache(cache)
                .setFilterPolicy(FilterPolicy.newBloom(10))) {
            options = Options.newOptions()
                    .setCreateIfMissing(true)
                    .enableStatistics()
                    .setWriteBufferSize(MemorySize.ofMB(4))
                    .setPrefixExtractor(SliceTransform.newFixedPrefix(Dataset.PREFIX_LENGTH))
                    .setTableFormatConfig(table);
        }
        db = RocksDB.openReadWrite(dir, options);
        dataset.load(db);
        metrics = RocksDBMetrics.builder(db).statistics(options).tickers(Set.of(TickerType.values())).build();
        metrics.bindTo(registry);
    }

    @AfterAll
    void close() {
        metrics.close();
        db.close();
        options.close();
        cache.close();
    }

    /// Every ticker's current value, keyed by ticker name (`rocksdb.` prefix dropped).
    private Map<String, Double> snapshot() {
        Map<String, Double> values = new TreeMap<>();
        for (Meter meter : registry.getMeters()) {
            if (meter instanceof FunctionCounter counter) {
                values.put(meter.getId().getName().substring("rocksdb.".length()), counter.count());
            }
        }
        return values;
    }

    /// Runs `query` and returns how much each ticker moved, printing the non-zero ones under `label`.
    private Delta profile(String label, Runnable query) {
        Map<String, Double> before = snapshot();
        query.run();
        Map<String, Double> after = snapshot();
        Map<String, Double> moved = new TreeMap<>();
        after.forEach((name, value) -> {
            double d = value - before.getOrDefault(name, 0.0);
            if (d != 0) {
                moved.put(name, d);
            }
        });
        System.out.println("QUERY " + label);
        moved.forEach((name, d) -> System.out.printf("QUERY   %-40s %,.0f%n", name, d));
        return new Delta(moved);
    }

    private record Delta(Map<String, Double> moved) {
        double get(String ticker) {
            return moved.getOrDefault(ticker, 0.0);
        }
    }

    private List<Long> randomKeyNumbers(int count, long seed) {
        var random = new SplittableRandom(seed);
        List<Long> numbers = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            numbers.add(random.nextLong(dataset.numKeys()));
        }
        return numbers;
    }

    @Test
    void pointLookupsOfExistingKeys() {
        // Given
        List<Long> keys = randomKeyNumbers(LOOKUPS, 1);

        // When
        Delta delta = profile("point lookups, existing keys", () -> keys.forEach(i -> db.get(dataset.key(i))));

        // Then — every get is counted, found in some level, and returns its value's bytes. With 1 MB of cache for
        // 20 MB of data, random gets mostly miss the data block cache and go to the SST file.
        assertThat(delta.get("number.keys.read")).isEqualTo(LOOKUPS);
        assertThat(delta.get("get.hit.l0") + delta.get("get.hit.l1") + delta.get("get.hit.l2.and.up"))
                .isEqualTo(LOOKUPS);
        assertThat(delta.get("bytes.read")).isEqualTo((double) LOOKUPS * VALUE_SIZE);
        assertThat(delta.get("block.cache.data.miss")).isGreaterThan(delta.get("block.cache.data.hit"));
    }

    @Test
    void pointLookupsOfMissingKeys() {
        // Given
        List<Long> keys = randomKeyNumbers(LOOKUPS, 2);

        // When
        Delta delta = profile("point lookups, missing keys", () -> keys.forEach(i -> db.get(dataset.missingKey(i))));

        // Then — the keys sit inside every file's key range, so only the bloom filter can rule a file out: it does,
        // nearly always (10 bits/key is ~1% false positives per file), and almost no data block is read.
        assertThat(delta.get("number.keys.read")).isEqualTo(LOOKUPS);
        assertThat(delta.get("bytes.read")).isZero();
        assertThat(delta.get("bloom.filter.useful")).isGreaterThanOrEqualTo(LOOKUPS * 0.95);
        assertThat(delta.get("block.cache.data.miss") + delta.get("block.cache.data.hit"))
                .isLessThan(LOOKUPS * 0.1);
    }

    @Test
    void workingSetThatFitsInCacheGoesWarm() {
        // Given — 100 keys: their data blocks fit in the 1 MB cache
        List<Long> keys = randomKeyNumbers(100, 3);
        Runnable query = () -> keys.forEach(i -> db.get(dataset.key(i)));

        // When
        Delta cold = profile("100 gets, first pass", query);
        Delta warm = profile("100 gets, second pass", query);

        // Then — the second pass is served from the block cache
        assertThat(warm.get("block.cache.data.miss")).isZero();
        assertThat(warm.get("block.cache.data.hit")).isGreaterThanOrEqualTo(100);
        assertThat(cold.get("block.cache.data.miss")).isPositive();
    }

    @Test
    void fullScan() {
        // Given
        long[] seen = new long[1];

        // When
        Delta delta = profile("full scan", () -> {
            try (var it = db.newIterator()) {
                for (it.seekToFirst(); it.isValid(); it.next()) {
                    seen[0]++;
                }
            }
        });

        // Then — one positioning call (seekToFirst counts as a seek), one next per key, and every key/value pair's
        // bytes go through the iterator. A scan does not fill keys.read or bytes.read: those are Get-only, so a
        // scan-heavy service looks "idle" on them while iter.bytes.read and number.db.next carry the load.
        // compressionRatio(1.0) makes values random: RocksDB finds the blocks not worth compressing and stores them
        // raw, so the scan decompresses nothing.
        assertThat(seen[0]).isEqualTo(dataset.numKeys());
        assertThat(delta.get("number.db.seek")).isEqualTo(1);
        assertThat(delta.get("number.db.next")).isEqualTo(dataset.numKeys());
        assertThat(delta.get("iter.bytes.read")).isEqualTo((double) dataset.numKeys() * (24 + VALUE_SIZE));
        assertThat(delta.get("bytes.read")).isZero();
        assertThat(delta.get("number.block.decompressed")).isZero();
    }

    @Test
    void boundedRangeScan() {
        // Given — 500 consecutive keys starting at key 10,000
        byte[] from = dataset.key(10_000);
        byte[] to = dataset.key(10_500);

        // When
        Delta delta = profile("range scan of 500 keys with iterate_upper_bound", () -> {
            try (var readOptions = ReadOptions.newReadOptions().setIterateUpperBound(to);
                 var it = db.newIterator(readOptions)) {
                for (it.seek(from); it.isValid(); it.next()) {
                    it.value();
                }
            }
        });

        // Then — a seek plus one next per key; the upper bound stops the scan without touching the rest of the data
        assertThat(delta.get("number.db.seek")).isEqualTo(1);
        assertThat(delta.get("number.db.seek.found")).isEqualTo(1);
        assertThat(delta.get("number.db.next.found")).isEqualTo(499);
        assertThat(delta.get("iter.bytes.read")).isEqualTo(500.0 * (24 + VALUE_SIZE));
    }

    @Test
    void prefixSeeks() {
        // Given — 50 prefix groups of KEYS_PER_PREFIX keys each
        var random = new SplittableRandom(4);
        List<byte[]> prefixes = new ArrayList<>();
        for (int i = 0; i < 50; i++) {
            prefixes.add(dataset.prefix(random.nextLong(dataset.numKeys() / KEYS_PER_PREFIX)));
        }

        // When
        Delta delta = profile("50 prefix seeks", () -> {
            try (var readOptions = ReadOptions.newReadOptions().setPrefixSameAsStart(true);
                 var it = db.newIterator(readOptions)) {
                for (byte[] prefix : prefixes) {
                    for (it.seek(prefix); it.isValid(); it.next()) {
                        it.key();
                    }
                }
            }
        });

        // Then — each seek walks exactly its group, and consults the prefix filter of every file it positions in.
        // Iterator prefix filtering is reported per level by *.level.seek.filter.match (and .filtered when a file
        // is skipped), not by bloom.filter.prefix.checked, which only point lookups move.
        assertThat(delta.get("number.db.seek")).isEqualTo(50);
        assertThat(delta.get("number.db.next.found")).isEqualTo(50.0 * (KEYS_PER_PREFIX - 1));
        assertThat(delta.get("last.level.seek.filter.match") + delta.get("non.last.level.seek.filter.match"))
                .isGreaterThanOrEqualTo(50);
        assertThat(delta.get("bloom.filter.prefix.checked")).isZero();
    }

    @Test
    void multiGet() {
        // Given — 10 batches of 100 keys
        List<Long> numbers = randomKeyNumbers(LOOKUPS, 5);
        List<List<byte[]>> batches = new ArrayList<>();
        for (int b = 0; b < 10; b++) {
            batches.add(numbers.subList(b * 100, (b + 1) * 100).stream().map(dataset::key).toList());
        }

        // When
        Delta delta = profile("10 multi-gets of 100 keys", () -> {
            try (var batch = ReadBatch.create(db, 100)) {
                batches.forEach(batch::get);
            }
        });

        // Then — multi-get has its own tickers: calls, keys, found keys, bytes
        assertThat(delta.get("number.multiget.calls")).isEqualTo(10);
        assertThat(delta.get("number.multiget.keys.read")).isEqualTo(LOOKUPS);
        assertThat(delta.get("number.multiget.keys.found")).isEqualTo(LOOKUPS);
        assertThat(delta.get("number.multiget.bytes.read")).isEqualTo((double) LOOKUPS * VALUE_SIZE);
    }

    @Test
    void scanOverTombstonesLooksCheapButIsNot(@TempDir Path dir) {
        // Given — a separate database: 20,000 keys, the first 10,000 deleted one by one and flushed
        var small = Dataset.builder().numKeys(20_000).build();
        var localRegistry = new SimpleMeterRegistry();
        try (var localOptions = Options.newOptions().setCreateIfMissing(true).enableStatistics();
             ReadWriteDB local = RocksDB.openReadWrite(dir, localOptions);
             var localMetrics = RocksDBMetrics.builder(local).statistics(localOptions)
                     .tickers(Set.of(TickerType.values())).build();
             var flushOptions = FlushOptions.newFlushOptions().setWait(true)) {
            small.load(local);
            for (long i = 0; i < 10_000; i++) {
                local.delete(small.key(i));
            }
            local.flush(flushOptions);
            localMetrics.bindTo(localRegistry);
            double skipBefore = localRegistry.get("rocksdb.number.iter.skip").functionCounter().count();
            byte[][] first = new byte[1][];

            // When — "give me the first key": one seek, no next
            try (var it = local.newIterator()) {
                it.seekToFirst();
                first[0] = it.key();
            }
            double skipped = localRegistry.get("rocksdb.number.iter.skip").functionCounter().count() - skipBefore;

            // Then — the iterator stepped over every tombstone to find it: nothing in seek/next counts says so,
            // number.iter.skip does
            System.out.printf("QUERY seekToFirst over 10,000 tombstones%nQUERY   number.iter.skip %,.0f%n", skipped);
            assertThat(first[0]).isEqualTo(small.key(10_000));
            assertThat(skipped).isGreaterThanOrEqualTo(10_000);
        }
    }

    @Test
    void concurrentLoadPollutesTickersButNotPerfContext() throws Exception {
        // Given — a background thread doing random gets the whole time
        var stop = new AtomicBoolean();
        var background = Thread.ofPlatform().start(() -> {
            var random = new SplittableRandom(6);
            while (!stop.get()) {
                db.get(dataset.key(random.nextLong(dataset.numKeys())));
            }
        });
        List<Long> keys = randomKeyNumbers(100, 7);
        long[] perThreadBlockReads = new long[1];

        // When
        Delta delta;
        try {
            PerfContext.setPerfLevel(PerfLevel.ENABLE_COUNT);
            var perf = PerfContext.newPerfContext();
            delta = profile("100 gets while another thread reads", () -> keys.forEach(i -> db.get(dataset.key(i))));
            perThreadBlockReads[0] = perf.metric(PerfMetric.BLOCK_READ_COUNT);
            perf.reset();
        } finally {
            PerfContext.setPerfLevel(PerfLevel.DISABLE);
            stop.set(true);
            background.join();
        }

        // Then — the ticker delta includes the other thread's gets; the perf context only this thread's block reads
        System.out.printf("QUERY   perf_context.block_read_count (this thread) %,d%n", perThreadBlockReads[0]);
        assertThat(delta.get("number.keys.read")).isGreaterThan(100);
        assertThat(perThreadBlockReads[0]).isBetween(1L, 100L * 4);
    }

    @Test
    void datasetValuesRoundTrip() {
        // Given
        List<Long> keys = randomKeyNumbers(100, 8);

        // When
        List<Boolean> matches = keys.stream().map(i -> Arrays.equals(db.get(dataset.key(i)), dataset.value(i))).toList();

        // Then
        assertThat(matches).containsOnly(true);
    }
}
