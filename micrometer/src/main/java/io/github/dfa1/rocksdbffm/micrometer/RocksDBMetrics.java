package io.github.dfa1.rocksdbffm.micrometer;

import io.github.dfa1.rocksdbffm.ColumnFamilyHandle;
import io.github.dfa1.rocksdbffm.HistogramType;
import io.github.dfa1.rocksdbffm.Options;
import io.github.dfa1.rocksdbffm.Property;
import io.github.dfa1.rocksdbffm.RocksDBReadOperations;
import io.github.dfa1.rocksdbffm.StatisticsHistogramData;
import io.github.dfa1.rocksdbffm.TickerType;
import io.micrometer.core.instrument.FunctionCounter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.Meter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Tag;
import io.micrometer.core.instrument.Tags;
import io.micrometer.core.instrument.binder.MeterBinder;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.Set;
import java.util.function.ToDoubleFunction;

/// Publishes one database's RocksDB statistics and properties to Micrometer.
///
/// **Beta:** meter names, tags and default sets may still change in a minor release.
///
/// Nothing is polled in the background: every meter reads RocksDB when the registry samples it, so the cost is one
/// native call per meter per scrape. What gets bound:
///
/// - each [TickerType] as a [FunctionCounter] named `rocksdb.<ticker>` (`BLOCK_CACHE_HIT` becomes
///   `rocksdb.block.cache.hit`), only when [Builder#statistics(Options)] is set;
/// - each [HistogramType] as gauges `rocksdb.<histogram>.percentile` (tag `phi` = `0.5`, `0.95`, `0.99`) and
///   `rocksdb.<histogram>.max`, plus counters `rocksdb.<histogram>.count` and `rocksdb.<histogram>.sum`. These are
///   RocksDB's own percentiles, cumulative since the database was opened: the C API exposes no buckets for Micrometer
///   to aggregate itself. Units are RocksDB's: microseconds for the timing histograms;
/// - each numeric [Property] as a gauge named after the property (`rocksdb.estimate-num-keys`). A per-column-family
///   property is bound once per column family given to [Builder#columnFamilies(List)], tagged `cf`, or once for the
///   default column family otherwise. A database-wide one (running compactions and flushes, snapshots, write stops
///   and delayed write rate, file deletions) is always bound once, without `cf`, since every column family would
///   report the same value.
///
/// Statistics are not free: `Options.enableStatistics()` adds a few percent of overhead to every read and write,
/// more at [io.github.dfa1.rocksdbffm.StatsLevel#ALL]. Properties cost nothing until read, and most numeric ones are
/// cheap counters; `rocksdb.estimate-live-data-size` and the `total`/`live-sst-files-size` ones walk the current
/// version's files.
///
/// Lifecycle: [#close()] removes every meter from every registry it was bound to; close it before the database and
/// the statistics `Options`. A meter sampled after the database or `Options` is closed reports `NaN` instead of
/// throwing, and a scrape racing the database's `close()` is safe. Closing the `Options`, or dropping a bound column
/// family, while a scrape reads it is not: keep both until this binder is closed.
///
/// Each binder's meters must be distinguishable by name and tags: [#bindTo(MeterRegistry)] throws if one is already
/// registered, so give each database its own tag (`db=...`). Binding with and without
/// [Builder#columnFamilies(List)] to one registry also fails, since the same names would carry different tag keys.
///
/// A [io.github.dfa1.rocksdbffm.TransactionDB] cannot be bound: it does not implement [RocksDBReadOperations].
///
/// ```java
/// try (var metrics = RocksDBMetrics.builder(db).statistics(options).tags(Tags.of("db", "users")).build()) {
///     metrics.bindTo(registry);
///     // ...
/// }
/// ```
public final class RocksDBMetrics implements MeterBinder, AutoCloseable {

    /// Tickers bound by default: block cache, memtable, bytes and keys read/written, compaction/flush I/O and stalls.
    public static final Set<TickerType> DEFAULT_TICKERS = Set.copyOf(EnumSet.of(
            TickerType.BLOCK_CACHE_HIT, TickerType.BLOCK_CACHE_MISS,
            TickerType.MEMTABLE_HIT, TickerType.MEMTABLE_MISS,
            TickerType.BLOOM_FILTER_USEFUL,
            TickerType.NUMBER_KEYS_READ, TickerType.NUMBER_KEYS_WRITTEN,
            TickerType.BYTES_READ, TickerType.BYTES_WRITTEN, TickerType.WAL_FILE_BYTES,
            TickerType.COMPACT_READ_BYTES, TickerType.COMPACT_WRITE_BYTES, TickerType.FLUSH_WRITE_BYTES,
            TickerType.STALL_MICROS));

    /// Histograms bound by default: get, write, seek and multi-get latency, compaction time, SST read latency.
    public static final Set<HistogramType> DEFAULT_HISTOGRAMS = Set.copyOf(EnumSet.of(
            HistogramType.DB_GET, HistogramType.DB_WRITE, HistogramType.DB_SEEK, HistogramType.DB_MULTIGET,
            HistogramType.COMPACTION_TIME, HistogramType.SST_READ_MICROS));

    /// Properties bound by default: background work, memtable and block cache usage, pending compaction, write
    /// stops, estimated keys and live data size.
    public static final Set<Property> DEFAULT_PROPERTIES = Set.copyOf(EnumSet.of(
            Property.NUM_RUNNING_COMPACTIONS, Property.NUM_RUNNING_FLUSHES,
            Property.NUM_IMMUTABLE_MEM_TABLE, Property.CUR_SIZE_ALL_MEM_TABLES,
            Property.BLOCK_CACHE_USAGE, Property.BLOCK_CACHE_PINNED_USAGE,
            Property.ESTIMATE_PENDING_COMPACTION_BYTES, Property.IS_WRITE_STOPPED,
            Property.ACTUAL_DELAYED_WRITE_RATE, Property.BACKGROUND_ERRORS,
            Property.ESTIMATE_NUM_KEYS, Property.ESTIMATE_LIVE_DATA_SIZE, Property.LIVE_SST_FILES_SIZE,
            Property.NUM_LIVE_VERSIONS, Property.NUM_SNAPSHOTS));

    private final RocksDBReadOperations db;
    private final Options statistics;
    private final List<ColumnFamilyHandle> columnFamilies;
    private final Tags tags;
    private final Set<TickerType> tickers;
    private final Set<HistogramType> histograms;
    private final Set<Property> properties;
    private final List<Bound> bound;

    /// Properties that read database-wide state, the same for every column family.
    private static final Set<Property> DB_WIDE = Set.copyOf(EnumSet.of(
            Property.NUM_RUNNING_COMPACTIONS, Property.NUM_RUNNING_FLUSHES,
            Property.NUM_SNAPSHOTS, Property.OLDEST_SNAPSHOT_TIME, Property.OLDEST_SNAPSHOT_SEQUENCE,
            Property.IS_WRITE_STOPPED, Property.ACTUAL_DELAYED_WRITE_RATE, Property.IS_FILE_DELETIONS_ENABLED));

    private record Bound(MeterRegistry registry, Meter meter) {
    }

    private RocksDBMetrics(Builder builder) {
        this.db = builder.db;
        this.statistics = builder.statistics;
        this.columnFamilies = List.copyOf(builder.columnFamilies);
        this.tags = builder.tags;
        this.tickers = Set.copyOf(builder.tickers);
        this.histograms = Set.copyOf(builder.histograms);
        for (Property property : builder.properties) {
            if (property.type() != Property.Type.NUMERIC) {
                throw new IllegalArgumentException("not a numeric property: " + property);
            }
        }
        this.properties = Set.copyOf(builder.properties);
        if (statistics != null && statistics.getStatisticsString() == null) {
            throw new IllegalArgumentException("statistics are not enabled on these Options: call enableStatistics()");
        }
        this.bound = new ArrayList<>();
    }

    /// Starts configuring the meters for `db`, with the default tickers, histograms and properties.
    ///
    /// @param db the database to read properties from
    /// @return a new builder
    public static Builder builder(RocksDBReadOperations db) {
        return new Builder(db);
    }

    /// Registers this database's meters with `registry`. May be called for several registries. On failure nothing is
    /// left registered with `registry`.
    ///
    /// @param registry the registry to register the meters with
    /// @throws IllegalStateException if a meter with the same name and tags is already registered
    @Override
    public synchronized void bindTo(MeterRegistry registry) {
        // requireAbsent + register must be atomic against other RocksDBMetrics binders on the same registry: otherwise
        // two binders with the same tags both pass the check, Micrometer hands the loser the winner's meter, and the
        // loser's rollback below removes it from under the winner. Micrometer locks a private object, never the
        // registry. Code that registers meters without this lock (another MeterBinder racing on the same names) is
        // not covered: give each source its own names or tags.
        synchronized (registry) {
            int start = bound.size();
            try {
                bindAll(registry);
            } catch (RuntimeException e) {
                List<Bound> added = bound.subList(start, bound.size());
                added.forEach(b -> registry.remove(b.meter()));
                added.clear();
                throw e;
            }
        }
    }

    private void bindAll(MeterRegistry registry) {
        if (statistics != null) {
            for (TickerType ticker : tickers) {
                String name = meterName(ticker.name());
                requireAbsent(registry, name, tags);
                add(registry, FunctionCounter.builder(name, statistics, safe(o -> {
                    db.dbPtr(); // see read(...)
                    return o.getTickerCount(ticker);
                }))
                        .tags(tags).register(registry));
            }
            for (HistogramType histogram : histograms) {
                bindHistogram(registry, histogram);
            }
        }
        for (Property property : properties) {
            String name = property.propertyName();
            if (columnFamilies.isEmpty() || DB_WIDE.contains(property)) {
                requireAbsent(registry, name, tags);
                add(registry, Gauge.builder(name, db, safe(d -> d.getLongProperty(property).orElseThrow()))
                        .tags(tags).register(registry));
                continue;
            }
            for (ColumnFamilyHandle cf : columnFamilies) {
                Tags cfTags = tags.and("cf", cf.getName().toString());
                requireAbsent(registry, name, cfTags);
                add(registry, Gauge.builder(name, db, safe(d -> d.getLongProperty(cf, property).orElseThrow()))
                        .tags(cfTags).register(registry));
            }
        }
    }

    private void bindHistogram(MeterRegistry registry, HistogramType histogram) {
        String name = meterName(histogram.name());
        bindPercentile(registry, name, histogram, "0.5", StatisticsHistogramData::getMedian);
        bindPercentile(registry, name, histogram, "0.95", StatisticsHistogramData::getP95);
        bindPercentile(registry, name, histogram, "0.99", StatisticsHistogramData::getP99);
        requireAbsent(registry, name + ".max", tags);
        add(registry, Gauge.builder(name + ".max", statistics,
                        safe(o -> read(o, histogram, StatisticsHistogramData::getMax)))
                .tags(tags).register(registry));
        requireAbsent(registry, name + ".count", tags);
        add(registry, FunctionCounter.builder(name + ".count", statistics,
                        safe(o -> read(o, histogram, StatisticsHistogramData::getCount)))
                .tags(tags).register(registry));
        requireAbsent(registry, name + ".sum", tags);
        add(registry, FunctionCounter.builder(name + ".sum", statistics,
                        safe(o -> read(o, histogram, StatisticsHistogramData::getSum)))
                .tags(tags).register(registry));
    }

    private void bindPercentile(MeterRegistry registry, String name, HistogramType histogram, String phi,
                                ToDoubleFunction<StatisticsHistogramData> field) {
        Tags phiTags = tags.and("phi", phi);
        requireAbsent(registry, name + ".percentile", phiTags);
        add(registry, Gauge.builder(name + ".percentile", statistics, safe(o -> read(o, histogram, field)))
                .tags(phiTags).register(registry));
    }

    // ponytail: one native call per histogram field (6 per histogram per scrape); cache per scrape if it shows up.
    // A fresh container per read: concurrent scrapes never share one, and there is nothing left to close.
    private double read(Options options, HistogramType histogram,
                               ToDoubleFunction<StatisticsHistogramData> field) {
        db.dbPtr(); // statistics live in the Options and outlive the database: report NaN once it is closed
        try (StatisticsHistogramData data = StatisticsHistogramData.newStatisticsHistogramData()) {
            options.getHistogramData(histogram, data);
            return field.applyAsDouble(data);
        }
    }

    // Micrometer hands back the meter already registered under the same id and drops the new one's function: this
    // binder would publish another database's values, and remove that meter on close.
    private static void requireAbsent(MeterRegistry registry, String name, Tags meterTags) {
        if (registry.find(name).tags(meterTags).meter() != null) {
            throw new IllegalStateException("meter " + name + meterTags + " is already registered: give each database"
                    + " distinct tags, and bind each binder once per registry");
        }
    }

    private void add(MeterRegistry registry, Meter meter) {
        bound.add(new Bound(registry, meter));
    }

    /// A closed database or `Options` throws [IllegalStateException]; an unsupported property is empty. Both read as
    /// `NaN`, which registries treat as "no sample", rather than failing the whole scrape.
    private static <T> ToDoubleFunction<T> safe(ToDoubleFunction<T> read) {
        return obj -> {
            try {
                return read.applyAsDouble(obj);
            } catch (IllegalStateException | NoSuchElementException e) {
                return Double.NaN;
            }
        };
    }

    private static String meterName(String constant) {
        return "rocksdb." + constant.toLowerCase(Locale.ROOT).replace('_', '.');
    }

    /// Removes every meter this binder registered from the registries it was bound to.
    @Override
    public synchronized void close() {
        for (Bound b : bound) {
            b.registry().remove(b.meter());
        }
        bound.clear();
    }

    /// Configures a [RocksDBMetrics].
    public static final class Builder {

        private final RocksDBReadOperations db;
        private Options statistics;
        private List<ColumnFamilyHandle> columnFamilies;
        private Tags tags;
        private Set<TickerType> tickers;
        private Set<HistogramType> histograms;
        private Set<Property> properties;

        private Builder(RocksDBReadOperations db) {
            this.db = Objects.requireNonNull(db, "db");
            this.columnFamilies = List.of();
            this.tags = Tags.empty();
            this.tickers = DEFAULT_TICKERS;
            this.histograms = DEFAULT_HISTOGRAMS;
            this.properties = DEFAULT_PROPERTIES;
        }

        /// Sets the `Options` the database was opened with, to publish its tickers and histograms. Without it only
        /// properties are published. They must have `enableStatistics()` called before the database was opened;
        /// [#build()] rejects them otherwise.
        ///
        /// @param options the database's options, kept open until the binder is closed
        /// @return this builder
        public Builder statistics(Options options) {
            this.statistics = Objects.requireNonNull(options, "options");
            return this;
        }

        /// Publishes properties once per column family, tagged `cf`, instead of only for the default one.
        ///
        /// @param columnFamilies the handles to read properties for, all of this database
        /// @return this builder
        public Builder columnFamilies(List<ColumnFamilyHandle> columnFamilies) {
            this.columnFamilies = List.copyOf(columnFamilies);
            return this;
        }

        /// Adds tags to every meter, typically one identifying the database.
        ///
        /// @param tags the tags to add
        /// @return this builder
        public Builder tags(Iterable<Tag> tags) {
            this.tags = this.tags.and(tags);
            return this;
        }

        /// Replaces [#DEFAULT_TICKERS].
        ///
        /// @param tickers the tickers to publish
        /// @return this builder
        public Builder tickers(Set<TickerType> tickers) {
            this.tickers = Set.copyOf(tickers);
            return this;
        }

        /// Replaces [#DEFAULT_HISTOGRAMS].
        ///
        /// @param histograms the histograms to publish
        /// @return this builder
        public Builder histograms(Set<HistogramType> histograms) {
            this.histograms = Set.copyOf(histograms);
            return this;
        }

        /// Replaces [#DEFAULT_PROPERTIES].
        ///
        /// @param properties the properties to publish, all [Property.Type#NUMERIC]
        /// @return this builder
        public Builder properties(Set<Property> properties) {
            this.properties = Set.copyOf(properties);
            return this;
        }

        /// Builds the binder; call [RocksDBMetrics#bindTo(MeterRegistry)] to register its meters.
        ///
        /// @return the binder
        /// @throws IllegalArgumentException if a property is not numeric, or statistics are not enabled on the
        ///                                  [#statistics(Options)] options
        public RocksDBMetrics build() {
            return new RocksDBMetrics(this);
        }
    }
}
