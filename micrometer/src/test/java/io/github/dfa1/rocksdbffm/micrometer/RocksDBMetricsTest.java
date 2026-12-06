package io.github.dfa1.rocksdbffm.micrometer;

import io.github.dfa1.rocksdbffm.ColumnFamilyDescriptor;
import io.github.dfa1.rocksdbffm.ColumnFamilyName;
import io.github.dfa1.rocksdbffm.HistogramType;
import io.github.dfa1.rocksdbffm.Options;
import io.github.dfa1.rocksdbffm.Property;
import io.github.dfa1.rocksdbffm.ReadWriteDB;
import io.github.dfa1.rocksdbffm.RocksDB;
import io.github.dfa1.rocksdbffm.TickerType;
import io.micrometer.core.instrument.Tags;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RocksDBMetricsTest {

    private static byte[] bytes(String s) {
        return s.getBytes(StandardCharsets.UTF_8);
    }

    @Test
    void publishesTickersHistogramsAndProperties(@TempDir Path dir) {
        // Given
        var registry = new SimpleMeterRegistry();
        try (var options = Options.newOptions().setCreateIfMissing(true).enableStatistics();
             ReadWriteDB db = RocksDB.openReadWrite(dir, options);
             var metrics = RocksDBMetrics.builder(db).statistics(options).tags(Tags.of("db", "test")).build()) {
            metrics.bindTo(registry);
            db.put(bytes("k"), bytes("v"));
            db.get(bytes("k"));

            // When
            double keysWritten = registry.get("rocksdb.number.keys.written").tag("db", "test").functionCounter().count();
            double getCount = registry.get("rocksdb.db.get.count").functionCounter().count();
            double p99 = registry.get("rocksdb.db.get.percentile").tag("phi", "0.99").gauge().value();
            double memtable = registry.get("rocksdb.cur-size-all-mem-tables").gauge().value();

            // Then
            assertThat(keysWritten).isEqualTo(1);
            assertThat(getCount).isEqualTo(1);
            assertThat(p99).isNotNegative();
            assertThat(memtable).isPositive();
        }
    }

    @Test
    void withoutStatisticsOnlyPropertiesArePublished(@TempDir Path dir) {
        // Given
        var registry = new SimpleMeterRegistry();
        try (var options = Options.newOptions().setCreateIfMissing(true);
             ReadWriteDB db = RocksDB.openReadWrite(dir, options);
             var metrics = RocksDBMetrics.builder(db).build()) {

            // When
            metrics.bindTo(registry);

            // Then
            assertThat(registry.getMeters()).hasSize(RocksDBMetrics.DEFAULT_PROPERTIES.size());
        }
    }

    @Test
    void columnFamiliesAreTagged(@TempDir Path dir) {
        // Given
        var registry = new SimpleMeterRegistry();
        try (var options = Options.newOptions().setCreateIfMissing(true);
             ReadWriteDB db = RocksDB.openReadWrite(dir, options)) {
            var users = db.createColumnFamily(ColumnFamilyDescriptor.of(ColumnFamilyName.of("users")));
            try (var metrics = RocksDBMetrics.builder(db)
                    .columnFamilies(List.of(db.getColumnFamily(ColumnFamilyName.DEFAULT), users))
                    .properties(Set.of(Property.NUM_ENTRIES_ACTIVE_MEM_TABLE))
                    .build()) {
                metrics.bindTo(registry);
                db.put(users, bytes("k"), bytes("v"));

                // When
                double usersEntries = registry.get("rocksdb.num-entries-active-mem-table").tag("cf", "users").gauge().value();
                double defaultEntries = registry.get("rocksdb.num-entries-active-mem-table").tag("cf", "default").gauge().value();

                // Then
                assertThat(usersEntries).isEqualTo(1);
                assertThat(defaultEntries).isZero();
            }
        }
    }

    @Test
    void dbWidePropertiesAreBoundOnceWithoutCfTag(@TempDir Path dir) {
        // Given
        var registry = new SimpleMeterRegistry();
        try (var options = Options.newOptions().setCreateIfMissing(true);
             ReadWriteDB db = RocksDB.openReadWrite(dir, options)) {
            var users = db.createColumnFamily(ColumnFamilyDescriptor.of(ColumnFamilyName.of("users")));
            try (var metrics = RocksDBMetrics.builder(db)
                    .columnFamilies(List.of(db.getColumnFamily(ColumnFamilyName.DEFAULT), users))
                    .properties(Set.of(Property.NUM_RUNNING_COMPACTIONS))
                    .build()) {

                // When
                metrics.bindTo(registry);

                // Then
                var meters = registry.find("rocksdb.num-running-compactions").meters();
                assertThat(meters).singleElement().satisfies(m -> assertThat(m.getId().getTag("cf")).isNull());
            }
        }
    }

    @Test
    void secondBinderWithSameTagsIsRejectedAndLeavesNothingBehind(@TempDir Path dir) {
        // Given
        var registry = new SimpleMeterRegistry();
        try (var options = Options.newOptions().setCreateIfMissing(true).enableStatistics();
             ReadWriteDB db = RocksDB.openReadWrite(dir, options);
             var first = RocksDBMetrics.builder(db).properties(Set.of(Property.ESTIMATE_NUM_KEYS)).build();
             var second = RocksDBMetrics.builder(db).statistics(options).build()) {
            first.bindTo(registry);

            // When
            var thrown = assertThatThrownBy(() -> second.bindTo(registry));

            // Then
            thrown.isInstanceOf(IllegalStateException.class);
            assertThat(registry.getMeters()).hasSize(1);
        }
    }

    @Test
    void statisticsMetersReadAsNaNOnceTheDatabaseIsClosed(@TempDir Path dir) {
        // Given
        var registry = new SimpleMeterRegistry();
        try (var options = Options.newOptions().setCreateIfMissing(true).enableStatistics()) {
            ReadWriteDB db = RocksDB.openReadWrite(dir, options);
            RocksDBMetrics.builder(db).statistics(options).build().bindTo(registry);
            db.put(bytes("k"), bytes("v"));
            db.close();

            // When
            double keysWritten = registry.get("rocksdb.number.keys.written").functionCounter().count();
            double p99 = registry.get("rocksdb.db.write.percentile").tag("phi", "0.99").gauge().value();

            // Then
            assertThat(keysWritten).isNaN();
            assertThat(p99).isNaN();
        }
    }

    @Test
    void rejectsOptionsWithoutStatistics(@TempDir Path dir) {
        // Given
        try (var options = Options.newOptions().setCreateIfMissing(true);
             ReadWriteDB db = RocksDB.openReadWrite(dir, options)) {
            var builder = RocksDBMetrics.builder(db).statistics(options);

            // When
            var thrown = assertThatThrownBy(builder::build);

            // Then
            thrown.isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Test
    void closedDatabaseReadsAsNaN(@TempDir Path dir) {
        // Given
        var registry = new SimpleMeterRegistry();
        try (var options = Options.newOptions().setCreateIfMissing(true)) {
            ReadWriteDB db = RocksDB.openReadWrite(dir, options);
            RocksDBMetrics.builder(db).properties(Set.of(Property.ESTIMATE_NUM_KEYS)).build().bindTo(registry);
            db.close();

            // When
            double value = registry.get("rocksdb.estimate-num-keys").gauge().value();

            // Then
            assertThat(value).isNaN();
        }
    }

    @Test
    void closeRemovesMeters(@TempDir Path dir) {
        // Given
        var registry = new SimpleMeterRegistry();
        try (var options = Options.newOptions().setCreateIfMissing(true).enableStatistics();
             ReadWriteDB db = RocksDB.openReadWrite(dir, options)) {
            var metrics = RocksDBMetrics.builder(db).statistics(options).build();
            metrics.bindTo(registry);

            // When
            metrics.close();

            // Then
            assertThat(registry.getMeters()).isEmpty();
        }
    }

    @Test
    void rejectsStringProperty(@TempDir Path dir) {
        // Given
        try (var options = Options.newOptions().setCreateIfMissing(true);
             ReadWriteDB db = RocksDB.openReadWrite(dir, options)) {
            var builder = RocksDBMetrics.builder(db).properties(Set.of(Property.STATS));

            // When
            var thrown = assertThatThrownBy(builder::build);

            // Then
            thrown.isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Test
    void customTickerSetReplacesTheDefaults(@TempDir Path dir) {
        // Given
        var registry = new SimpleMeterRegistry();
        try (var options = Options.newOptions().setCreateIfMissing(true).enableStatistics();
             ReadWriteDB db = RocksDB.openReadWrite(dir, options);
             var metrics = RocksDBMetrics.builder(db).statistics(options)
                     .tickers(Set.of(TickerType.NUMBER_KEYS_WRITTEN)).build()) {
            metrics.bindTo(registry);
            db.put(bytes("k"), bytes("v"));

            // When
            double keysWritten = registry.get("rocksdb.number.keys.written").functionCounter().count();

            // Then
            assertThat(keysWritten).isEqualTo(1);
            assertThat(registry.find("rocksdb.block.cache.hit").meter()).isNull();
        }
    }

    @Test
    void histogramMaxAndSumMetersReportValues(@TempDir Path dir) {
        // Given
        var registry = new SimpleMeterRegistry();
        try (var options = Options.newOptions().setCreateIfMissing(true).enableStatistics();
             ReadWriteDB db = RocksDB.openReadWrite(dir, options);
             var metrics = RocksDBMetrics.builder(db).statistics(options)
                     .histograms(Set.of(HistogramType.DB_GET)).build()) {
            metrics.bindTo(registry);
            db.put(bytes("k"), bytes("v"));
            db.get(bytes("k"));

            // When
            double max = registry.get("rocksdb.db.get.max").gauge().value();
            double sum = registry.get("rocksdb.db.get.sum").functionCounter().count();

            // Then
            assertThat(max).isNotNegative();
            assertThat(sum).isNotNegative();
        }
    }
}
