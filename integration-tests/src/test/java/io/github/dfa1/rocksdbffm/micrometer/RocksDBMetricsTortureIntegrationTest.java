package io.github.dfa1.rocksdbffm.micrometer;

import io.github.dfa1.rocksdbffm.FlushOptions;
import io.github.dfa1.rocksdbffm.MemorySize;
import io.github.dfa1.rocksdbffm.Options;
import io.github.dfa1.rocksdbffm.ReadWriteDB;
import io.github.dfa1.rocksdbffm.RocksDB;
import io.github.dfa1.rocksdbffm.WriteBatch;
import io.micrometer.core.instrument.FunctionCounter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.Meter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Tags;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.LongAdder;
import java.util.concurrent.locks.ReentrantReadWriteLock;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/// Torture test for [RocksDBMetrics]: writers, readers, flushes and compactions hammer one database while scraper
/// threads read every meter as fast as they can, the way a Prometheus endpoint under load would.
///
/// Two things are checked. First, that scraping is harmless and truthful under load: no scrape throws, no meter reads
/// `NaN` while the database is open, no ticker ever goes backwards, and once the workload stops the counters agree
/// with what the workload actually did (an in-memory oracle also checks the data itself). Second, that a database
/// closed in the middle of a scrape storm neither crashes the JVM nor fails a scrape: every meter just turns `NaN`.
///
/// The load phase runs for `-Dtorture.seconds` (default 5); raise it for a longer soak.
class RocksDBMetricsTortureIntegrationTest {

    private static final int SECONDS = Integer.getInteger("torture.seconds", 5);
    private static final int KEY_COUNT = 4_096;
    private static final int STRIPES = 64;
    private static final int WRITERS = 4;
    private static final int READERS = 4;
    private static final int SCRAPERS = 2;
    private static final int BATCH_SIZE = 8;

    /// A histogram's `.count` and `.sum` counters can go backwards: RocksDB's `HistogramStat::Add` is a relaxed load
    /// then store, so a preempted thread can write back a stale value over newer increments (see
    /// [MetricsProbeIntegrationTest]). Only tickers, updated with `fetch_add`, are checked for monotonicity.
    private static final Set<String> HISTOGRAM_COUNTERS = RocksDBMetrics.DEFAULT_HISTOGRAMS.stream()
            .map(h -> "rocksdb." + h.name().toLowerCase(Locale.ROOT).replace('_', '.'))
            .flatMap(name -> Stream.of(name + ".count", name + ".sum"))
            .collect(Collectors.toUnmodifiableSet());

    private static byte[] bytes(String s) {
        return s.getBytes(StandardCharsets.UTF_8);
    }

    private static byte[] key(int index) {
        return bytes("key-%05d".formatted(index));
    }

    /// Small memtables and files with an eager level-0 trigger, so a few seconds of load already flushes and compacts.
    private static Options tortureOptions() {
        return Options.newOptions()
                .setCreateIfMissing(true)
                .enableStatistics()
                .setWriteBufferSize(MemorySize.ofKB(64))
                .setTargetFileSizeBase(MemorySize.ofKB(64))
                .setLevel0FileNumCompactionTrigger(2)
                .setMaxBackgroundJobs(4);
    }

    /// Workload counters: what the threads did, to compare with what RocksDB reports.
    private static final class Workload {
        final LongAdder keysWritten;
        final LongAdder gets;
        final LongAdder flushes;
        final LongAdder compactions;

        Workload() {
            this.keysWritten = new LongAdder();
            this.gets = new LongAdder();
            this.flushes = new LongAdder();
            this.compactions = new LongAdder();
        }
    }

    /// Reads every meter of `registry` repeatedly until `stop` is set, failing on a ticker that goes backwards or,
    /// when `nanAllowed` returns false, on any `NaN`. Returns the number of scrapes done.
    private static long scrapeUntil(MeterRegistry registry, AtomicBoolean stop, AtomicBoolean nanAllowed) {
        Map<Meter.Id, Double> lastCount = new HashMap<>();
        long scrapes = 0;
        while (!stop.get()) {
            for (Meter meter : registry.getMeters()) {
                double value = switch (meter) {
                    case FunctionCounter c -> c.count();
                    case Gauge g -> g.value();
                    default -> throw new AssertionError("unexpected meter " + meter.getId());
                };
                if (Double.isNaN(value)) {
                    if (!nanAllowed.get()) {
                        throw new AssertionError(meter.getId() + " read NaN while the database is open");
                    }
                    continue;
                }
                if (meter instanceof FunctionCounter && !HISTOGRAM_COUNTERS.contains(meter.getId().getName())) {
                    Double previous = lastCount.put(meter.getId(), value);
                    if (previous != null && value < previous) {
                        throw new AssertionError(meter.getId() + " went backwards: " + previous + " -> " + value);
                    }
                }
            }
            scrapes++;
        }
        return scrapes;
    }

    @Test
    void metricsStayConsistentUnderMixedLoad(@TempDir Path dir) throws Exception {
        // Given
        var registry = new SimpleMeterRegistry();
        var locks = new ReentrantReadWriteLock[STRIPES];
        for (int i = 0; i < STRIPES; i++) {
            locks[i] = new ReentrantReadWriteLock();
        }
        var expected = new byte[KEY_COUNT][];
        var workload = new Workload();
        var stopLoad = new AtomicBoolean();
        var stopScrape = new AtomicBoolean();
        var never = new AtomicBoolean(false);
        var failures = new ConcurrentLinkedQueue<Throwable>();
        ExecutorService executor = Executors.newFixedThreadPool(WRITERS + READERS + 1 + SCRAPERS);

        try (var options = tortureOptions();
             ReadWriteDB db = RocksDB.openReadWrite(dir, options);
             var metrics = RocksDBMetrics.builder(db).statistics(options).tags(Tags.of("db", "torture")).build()) {
            metrics.bindTo(registry);
            List<Future<?>> load = new ArrayList<>();
            List<Future<Long>> scrapers = new ArrayList<>();
            long scrapes = 0;

            // When
            try {
                for (int s = 0; s < SCRAPERS; s++) {
                    scrapers.add(executor.submit(() -> scrapeUntil(registry, stopScrape, never)));
                }
                for (int w = 0; w < WRITERS; w++) {
                    load.add(executor.submit(() -> {
                        var random = ThreadLocalRandom.current();
                        while (!stopLoad.get()) {
                            // Keys of one stripe are index ≡ stripe (mod STRIPES), so a batch can stay under one lock.
                            int stripe = random.nextInt(STRIPES);
                            var lock = locks[stripe].writeLock();
                            int op = random.nextInt(10);
                            lock.lock();
                            try {
                                if (op < 6) {
                                    int index = stripe + STRIPES * random.nextInt(KEY_COUNT / STRIPES);
                                    byte[] value = bytes("v-" + random.nextLong() + "-" + "x".repeat(random.nextInt(256)));
                                    db.put(key(index), value);
                                    expected[index] = value;
                                    workload.keysWritten.increment();
                                } else if (op < 8) {
                                    int index = stripe + STRIPES * random.nextInt(KEY_COUNT / STRIPES);
                                    db.delete(key(index));
                                    expected[index] = null;
                                    workload.keysWritten.increment();
                                } else {
                                    try (var batch = WriteBatch.create()) {
                                        var staged = new HashMap<Integer, byte[]>();
                                        for (int i = 0; i < BATCH_SIZE; i++) {
                                            int index = stripe + STRIPES * random.nextInt(KEY_COUNT / STRIPES);
                                            byte[] value = bytes("b-" + random.nextLong());
                                            batch.put(key(index), value);
                                            staged.put(index, value);
                                        }
                                        db.write(batch);
                                        staged.forEach((index, value) -> expected[index] = value);
                                        workload.keysWritten.add(BATCH_SIZE);
                                    }
                                }
                            } finally {
                                lock.unlock();
                            }
                        }
                        return null;
                    }));
                }
                for (int r = 0; r < READERS; r++) {
                    load.add(executor.submit(() -> {
                        var random = ThreadLocalRandom.current();
                        while (!stopLoad.get()) {
                            int index = random.nextInt(KEY_COUNT);
                            var lock = locks[index % STRIPES].readLock();
                            lock.lock();
                            try {
                                byte[] actual = db.get(key(index));
                                workload.gets.increment();
                                if (!Arrays.equals(actual, expected[index])) {
                                    throw new AssertionError("key " + index + " diverged from the oracle");
                                }
                            } finally {
                                lock.unlock();
                            }
                        }
                        return null;
                    }));
                }
                load.add(executor.submit(() -> {
                    var random = ThreadLocalRandom.current();
                    try (var flushOptions = FlushOptions.newFlushOptions().setWait(true)) {
                        while (!stopLoad.get()) {
                            if (random.nextInt(4) == 0) {
                                db.compactRange();
                                workload.compactions.increment();
                            } else {
                                db.flush(flushOptions);
                                workload.flushes.increment();
                            }
                            Thread.sleep(50);
                        }
                    }
                    return null;
                }));

                Thread.sleep(TimeUnit.SECONDS.toMillis(SECONDS));
            } finally {
                // Every thread is stopped and awaited before the resources close, even if submitting or sleeping
                // threw: a scraper still running would read the statistics of freed Options.
                stopLoad.set(true);
                for (Future<?> f : load) {
                    collect(f, failures);
                }
                // One quiet scrape window after the load: the final values must still be monotonic with the live ones.
                Thread.sleep(100);
                stopScrape.set(true);
                for (Future<Long> f : scrapers) {
                    Long n = collect(f, failures);
                    scrapes += n == null ? 0 : n;
                }
            }

            double keysWritten = registry.get("rocksdb.number.keys.written").functionCounter().count();
            double keysRead = registry.get("rocksdb.number.keys.read").functionCounter().count();
            double getCount = registry.get("rocksdb.db.get.count").functionCounter().count();
            double flushBytes = registry.get("rocksdb.flush.write.bytes").functionCounter().count();
            double compactBytes = registry.get("rocksdb.compact.write.bytes").functionCounter().count();
            double backgroundErrors = registry.get("rocksdb.background-errors").gauge().value();
            double liveSstBytes = registry.get("rocksdb.live-sst-files-size").gauge().value();
            long keysWrittenByWorkload = workload.keysWritten.sum();
            long getsByWorkload = workload.gets.sum();
            long flushes = workload.flushes.sum();
            long compactions = workload.compactions.sum();
            var finalState = new byte[KEY_COUNT][];
            for (int i = 0; i < KEY_COUNT; i++) {
                finalState[i] = db.get(key(i));
            }

            // Then
            assertThat(failures).isEmpty();
            assertThat(scrapes).isPositive();
            // Tickers are exact (fetch_add per core): they must match the workload to the unit.
            assertThat(keysWritten).isEqualTo(keysWrittenByWorkload);
            assertThat(keysRead).isEqualTo(getsByWorkload);
            // Histograms are not (see HISTOGRAM_COUNTERS): they may lose updates under contention, never gain any.
            assertThat(getCount).isPositive().isLessThanOrEqualTo(getsByWorkload);
            assertThat(flushBytes).isPositive();
            assertThat(compactBytes).isPositive();
            assertThat(backgroundErrors).isZero();
            assertThat(liveSstBytes).isPositive();
            assertThat(flushes).isPositive();
            assertThat(compactions).isPositive();
            assertThat(finalState).isDeepEqualTo(expected);
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    @Timeout(value = 5, unit = TimeUnit.MINUTES)
    void closingTheDatabaseDuringAScrapeStormTurnsMetersNaN(@TempDir Path dir) throws Exception {
        // Given
        int rounds = 20;
        var failures = new ConcurrentLinkedQueue<Throwable>();
        ExecutorService executor = Executors.newFixedThreadPool(SCRAPERS);
        List<Double> afterClose = new ArrayList<>();

        try {
            // When
            for (int round = 0; round < rounds; round++) {
                var registry = new SimpleMeterRegistry();
                var stop = new AtomicBoolean();
                var nanAllowed = new AtomicBoolean();
                List<Future<Long>> scrapers = new ArrayList<>();
                // db.close() below is the action under test; the try-with-resources close is then a no-op, and only
                // closes the database if something failed before it
                try (var options = tortureOptions();
                     ReadWriteDB db = RocksDB.openReadWrite(dir.resolve("round-" + round), options);
                     var metrics = RocksDBMetrics.builder(db).statistics(options).build()) {
                    try {
                        metrics.bindTo(registry);
                        for (int s = 0; s < SCRAPERS; s++) {
                            scrapers.add(executor.submit(() -> scrapeUntil(registry, stop, nanAllowed)));
                        }
                        for (int i = 0; i < 1_000; i++) {
                            db.put(key(i), bytes("v" + i));
                            db.get(key(i));
                        }
                        nanAllowed.set(true); // from here on a scrape may observe the closed database
                        db.close();
                        Thread.sleep(10);
                    } finally {
                        stop.set(true);
                        for (Future<Long> f : scrapers) {
                            collect(f, failures);
                        }
                    }
                    for (Meter meter : registry.getMeters()) {
                        afterClose.add(meter instanceof FunctionCounter c ? c.count() : ((Gauge) meter).value());
                    }
                }
            }

            // Then
            assertThat(failures).isEmpty();
            assertThat(afterClose).isNotEmpty().allMatch(v -> Double.isNaN(v));
        } finally {
            executor.shutdownNow();
        }
    }

    private static <T> T collect(Future<T> future, ConcurrentLinkedQueue<Throwable> failures) throws InterruptedException {
        try {
            return future.get(30, TimeUnit.SECONDS);
        } catch (ExecutionException e) {
            failures.add(e.getCause());
        } catch (TimeoutException e) {
            failures.add(e);
        }
        return null;
    }
}
