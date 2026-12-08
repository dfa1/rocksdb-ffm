package io.github.dfa1.rocksdbffm.micrometer;

import io.github.dfa1.rocksdbffm.ColumnFamilyDescriptor;
import io.github.dfa1.rocksdbffm.ColumnFamilyHandle;
import io.github.dfa1.rocksdbffm.ColumnFamilyName;
import io.github.dfa1.rocksdbffm.HistogramType;
import io.github.dfa1.rocksdbffm.MemorySize;
import io.github.dfa1.rocksdbffm.Options;
import io.github.dfa1.rocksdbffm.ReadWriteDB;
import io.github.dfa1.rocksdbffm.RocksDB;
import io.github.dfa1.rocksdbffm.TickerType;
import io.micrometer.core.instrument.FunctionCounter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.Meter;
import io.micrometer.core.instrument.Tags;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.DoubleStream;

import static org.assertj.core.api.Assertions.assertThat;

/// Probes for patterns that could break [RocksDBMetrics], each aimed at one suspected weak spot: lost or regressing
/// histogram updates, a database close racing scrapes of column-family properties, two binders racing on the same
/// tags, and percentiles read out of order. Every probe prints what it measured (`PROBE<n> ...` lines in the failsafe
/// output), so a long run documents the behavior even where nothing is asserted.
///
/// Each probe runs for `-Dprobe.seconds` (default 5); raise it to hunt for rarer interleavings.
@Timeout(value = 10, unit = TimeUnit.MINUTES)
class MetricsProbeIntegrationTest {

    private static final int SECONDS = Integer.getInteger("probe.seconds", 5);

    private static byte[] bytes(String s) {
        return s.getBytes(StandardCharsets.UTF_8);
    }

    private static double read(Meter m) {
        return m instanceof FunctionCounter c ? c.count() : ((Gauge) m).value();
    }

    /// Stops the workers and waits for them, before the caller's database and `Options` close: a scraper still
    /// running would read the statistics of freed `Options`.
    private static void stopAndAwait(AtomicBoolean stop, List<Future<?>> futures) throws Exception {
        stop.set(true);
        for (Future<?> f : futures) {
            f.get(30, TimeUnit.SECONDS);
        }
    }

    /// Oversubscribes the cores with `get` threads so RocksDB's histogram updates (a relaxed load then store, not an
    /// atomic add: `monitoring/histogram.cc`) collide. Lost updates and a `.count`/`.sum` that goes backwards are
    /// RocksDB behavior, reported but not asserted; the ticker, updated with `fetch_add`, must stay exact.
    @Test
    void histogramUpdatesUnderOversubscription(@TempDir Path dir) throws Exception {
        // Given
        int threads = Math.min(Runtime.getRuntime().availableProcessors() * 8, 256);
        var registry = new SimpleMeterRegistry();
        var stop = new AtomicBoolean();
        var regressions = new ConcurrentLinkedQueue<String>();
        var gets = new AtomicLong();
        ExecutorService executor = Executors.newFixedThreadPool(threads + 4);
        try (var options = Options.newOptions().setCreateIfMissing(true).enableStatistics();
             ReadWriteDB db = RocksDB.openReadWrite(dir, options);
             var metrics = RocksDBMetrics.builder(db).statistics(options).properties(Set.of()).build()) {
            metrics.bindTo(registry);
            for (int i = 0; i < 16; i++) {
                db.put(bytes("k" + i), bytes("v"));
            }
            List<Future<?>> futures = new ArrayList<>();

            // When
            try {
                for (int t = 0; t < threads; t++) {
                    futures.add(executor.submit(() -> {
                        var random = ThreadLocalRandom.current();
                        while (!stop.get()) {
                            db.get(bytes("k" + random.nextInt(16)));
                            gets.incrementAndGet();
                        }
                        return null;
                    }));
                }
                for (int s = 0; s < 4; s++) {
                    futures.add(executor.submit(() -> {
                        var count = registry.get("rocksdb.db.get.count").functionCounter();
                        var sum = registry.get("rocksdb.db.get.sum").functionCounter();
                        double lastCount = 0;
                        double lastSum = 0;
                        while (!stop.get()) {
                            double c = count.count();
                            double s2 = sum.count();
                            if (c < lastCount) {
                                regressions.add("count " + lastCount + " -> " + c);
                            }
                            if (s2 < lastSum) {
                                regressions.add("sum " + lastSum + " -> " + s2);
                            }
                            lastCount = c;
                            lastSum = s2;
                        }
                        return null;
                    }));
                }
                Thread.sleep(TimeUnit.SECONDS.toMillis(SECONDS));
            } finally {
                stopAndAwait(stop, futures);
            }
            long totalGets = gets.get();
            double histogramCount = registry.get("rocksdb.db.get.count").functionCounter().count();
            double keysRead = registry.get("rocksdb.number.keys.read").functionCounter().count();
            System.out.printf("PROBE1 threads=%d gets=%d histogramCount=%.0f lost=%.4f%% regressions=%d%n",
                    threads, totalGets, histogramCount, 100.0 * (totalGets - histogramCount) / totalGets,
                    regressions.size());
            regressions.stream().limit(10).forEach(r -> System.out.println("PROBE1   " + r));

            // Then
            assertThat(keysRead).isEqualTo(totalGets);
            assertThat(histogramCount).isLessThanOrEqualTo(totalGets);
        } finally {
            executor.shutdownNow();
        }
    }

    /// Opens and closes databases with column families, every ticker and every histogram bound, while 8 threads scrape
    /// the registry nonstop: no scrape may fail and every meter must read `NaN` once the database is closed.
    @Test
    void columnFamilyPropertiesRacingClose(@TempDir Path dir) throws Exception {
        // Given
        int scrapers = 8;
        int rounds = 0;
        var failures = new ConcurrentLinkedQueue<Throwable>();
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(SECONDS);
        ExecutorService executor = Executors.newFixedThreadPool(scrapers + 1);
        try {
            // When
            while (System.nanoTime() < deadline) {
                var registry = new SimpleMeterRegistry();
                var stop = new AtomicBoolean();
                List<Future<?>> futures = new ArrayList<>();
                // db.close() below is the action under test; the try-with-resources close is then a no-op, and only
                // closes the database if something failed before it
                try (var options = Options.newOptions().setCreateIfMissing(true).enableStatistics()
                        .setWriteBufferSize(MemorySize.ofKB(64));
                     ReadWriteDB db = RocksDB.openReadWrite(dir.resolve("r" + rounds), options)) {
                    List<ColumnFamilyHandle> cfs = new ArrayList<>();
                    cfs.add(db.getColumnFamily(ColumnFamilyName.DEFAULT));
                    for (int i = 0; i < 4; i++) {
                        cfs.add(db.createColumnFamily(ColumnFamilyDescriptor.of(ColumnFamilyName.of("cf" + i))));
                    }
                    var metrics = RocksDBMetrics.builder(db).statistics(options).columnFamilies(cfs)
                            .tickers(Set.of(TickerType.values()))
                            .histograms(Set.of(HistogramType.values()))
                            .build();
                    metrics.bindTo(registry);
                    try {
                        for (int s = 0; s < scrapers; s++) {
                            futures.add(executor.submit(() -> {
                                while (!stop.get()) {
                                    for (Meter m : registry.getMeters()) {
                                        read(m);
                                    }
                                }
                                return null;
                            }));
                        }
                        futures.add(executor.submit(() -> {
                            var random = ThreadLocalRandom.current();
                            try {
                                while (!stop.get()) {
                                    db.put(cfs.get(random.nextInt(cfs.size())), bytes("k" + random.nextInt(10_000)),
                                            new byte[200]);
                                }
                            } catch (IllegalStateException closed) {
                                // expected once the database is closed
                            }
                            return null;
                        }));
                        Thread.sleep(ThreadLocalRandom.current().nextInt(5, 60));
                        db.close();
                        Thread.sleep(5);
                    } finally {
                        try {
                            stopAndAwait(stop, futures);
                        } catch (Exception e) {
                            failures.add(e);
                        }
                    }
                    long notNaN = registry.getMeters().stream().filter(m -> !Double.isNaN(read(m))).count();
                    if (notNaN > 0) {
                        failures.add(new AssertionError("round " + rounds + ": " + notNaN + " meters not NaN"));
                    }
                    metrics.close();
                }
                rounds++;
            }

            System.out.printf("PROBE2 rounds=%d failures=%d%n", rounds, failures.size());

            // Then
            assertThat(rounds).isPositive();
            assertThat(failures).isEmpty();
        } finally {
            executor.shutdownNow();
        }
    }

    /// Two binders for two databases, misconfigured with the same tags, bind to one registry at the same instant:
    /// exactly one must win, and the winner must keep all its meters. If both succeeded, one database's meters would
    /// silently read the other's values; if the loser's rollback removed a meter the winner registered, the winner
    /// would silently publish less than it was configured to.
    @Test
    void concurrentBindersWithSameTags(@TempDir Path dir) throws Exception {
        // Given
        int attempts = 2_000;
        int bothBound = 0;
        int bothFailed = 0;
        int winnerIncomplete = 0;
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try (var options = Options.newOptions().setCreateIfMissing(true).enableStatistics();
             ReadWriteDB db1 = RocksDB.openReadWrite(dir.resolve("a"), options);
             ReadWriteDB db2 = RocksDB.openReadWrite(dir.resolve("b"), options)) {
            int expectedMeters;
            var alone = new SimpleMeterRegistry();
            try (var solo = RocksDBMetrics.builder(db1).statistics(options).tags(Tags.of("db", "x")).build()) {
                solo.bindTo(alone);
                expectedMeters = alone.getMeters().size();
            }

            // When
            for (int i = 0; i < attempts; i++) {
                var registry = new SimpleMeterRegistry();
                var barrier = new CyclicBarrier(2);
                try (var a = RocksDBMetrics.builder(db1).statistics(options).tags(Tags.of("db", "x")).build();
                     var b = RocksDBMetrics.builder(db2).statistics(options).tags(Tags.of("db", "x")).build()) {
                    Future<Boolean> boundA = executor.submit(() -> {
                        barrier.await();
                        try {
                            a.bindTo(registry);
                            return true;
                        } catch (IllegalStateException e) {
                            return false;
                        }
                    });
                    Future<Boolean> boundB = executor.submit(() -> {
                        barrier.await();
                        try {
                            b.bindTo(registry);
                            return true;
                        } catch (IllegalStateException e) {
                            return false;
                        }
                    });
                    boolean wonA = boundA.get(30, TimeUnit.SECONDS);
                    boolean wonB = boundB.get(30, TimeUnit.SECONDS);
                    if (wonA && wonB) {
                        bothBound++;
                    } else if (!wonA && !wonB) {
                        bothFailed++;
                    } else if (registry.getMeters().size() != expectedMeters) {
                        winnerIncomplete++;
                    }
                }
            }

            System.out.printf("PROBE3 attempts=%d bothBound=%d bothFailed=%d winnerIncomplete=%d%n",
                    attempts, bothBound, bothFailed, winnerIncomplete);

            // Then
            assertThat(bothBound).isZero();
            assertThat(bothFailed).isZero();
            assertThat(winnerIncomplete).isZero();
        } finally {
            executor.shutdownNow();
        }
    }

    /// Under mixed put/get load with flushes, checks whether a scrape reads `p50 <= p95 <= p99 <= max` for each
    /// histogram. Reported, not asserted: each gauge takes its own snapshot of the histogram, so when latencies shift
    /// between the four reads (cold SST reads giving way to cached ones, a write stall ending) the order can
    /// legitimately break. What is asserted is that no percentile is ever negative, infinite or `NaN`.
    @Test
    void percentileOrderingUnderLoad(@TempDir Path dir) throws Exception {
        // Given
        var registry = new SimpleMeterRegistry();
        var stop = new AtomicBoolean();
        var outOfOrder = new ConcurrentLinkedQueue<String>();
        var invalid = new ConcurrentLinkedQueue<String>();
        var scrapes = new AtomicLong();
        ExecutorService executor = Executors.newFixedThreadPool(10);
        try (var options = Options.newOptions().setCreateIfMissing(true).enableStatistics()
                .setWriteBufferSize(MemorySize.ofKB(64));
             ReadWriteDB db = RocksDB.openReadWrite(dir, options);
             var metrics = RocksDBMetrics.builder(db).statistics(options).properties(Set.of()).build()) {
            metrics.bindTo(registry);
            List<Future<?>> futures = new ArrayList<>();

            // When
            try {
                for (int t = 0; t < 8; t++) {
                    futures.add(executor.submit(() -> {
                        var random = ThreadLocalRandom.current();
                        while (!stop.get()) {
                            db.put(bytes("k" + random.nextInt(50_000)), new byte[random.nextInt(4096)]);
                            db.get(bytes("k" + random.nextInt(50_000)));
                        }
                        return null;
                    }));
                }
                for (int s = 0; s < 2; s++) {
                    futures.add(executor.submit(() -> {
                        while (!stop.get()) {
                            for (String h : List.of("rocksdb.db.get", "rocksdb.db.write", "rocksdb.sst.read.micros")) {
                                double p50 = registry.get(h + ".percentile").tag("phi", "0.5").gauge().value();
                                double p95 = registry.get(h + ".percentile").tag("phi", "0.95").gauge().value();
                                double p99 = registry.get(h + ".percentile").tag("phi", "0.99").gauge().value();
                                double max = registry.get(h + ".max").gauge().value();
                                String reading = "%s p50=%.1f p95=%.1f p99=%.1f max=%.1f".formatted(h, p50, p95, p99, max);
                                if (!(p50 <= p95 && p95 <= p99 && p99 <= max)) {
                                    outOfOrder.add(reading);
                                }
                                if (DoubleStream.of(p50, p95, p99, max).anyMatch(v -> v < 0 || !Double.isFinite(v))) {
                                    invalid.add(reading);
                                }
                            }
                            scrapes.incrementAndGet();
                        }
                        return null;
                    }));
                }
                Thread.sleep(TimeUnit.SECONDS.toMillis(SECONDS));
            } finally {
                stopAndAwait(stop, futures);
            }
            long totalScrapes = scrapes.get();
            System.out.printf("PROBE4 scrapes=%d outOfOrder=%d invalid=%d%n", totalScrapes, outOfOrder.size(),
                    invalid.size());
            outOfOrder.stream().limit(10).forEach(r -> System.out.println("PROBE4   " + r));

            // Then
            assertThat(totalScrapes).isPositive();
            assertThat(invalid).isEmpty();
        } finally {
            executor.shutdownNow();
        }
    }
}
