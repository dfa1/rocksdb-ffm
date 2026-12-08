package io.github.dfa1.rocksdbffm.workload;

import io.github.dfa1.rocksdbffm.FlushOptions;
import io.github.dfa1.rocksdbffm.MemorySize;
import io.github.dfa1.rocksdbffm.Options;
import io.github.dfa1.rocksdbffm.ReadWriteDB;
import io.github.dfa1.rocksdbffm.SstFileWriter;
import io.github.dfa1.rocksdbffm.WriteBatch;
import io.github.dfa1.rocksdbffm.WriteOptions;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;
import java.util.SplittableRandom;

/// A deterministic synthetic key/value space, in the spirit of RocksDB's `db_bench` fill benchmarks: you choose how
/// many keys, how large keys and values are, how compressible values are and in which order they are written, then
/// [#load(ReadWriteDB)] writes them into a database you opened (and own).
///
/// Keys are the **even** indexes `0, 2, 4, ...` up to `2 * (numKeys - 1)`, encoded big-endian so byte order is index
/// order. [#missingKey(long)] returns the odd index in between: absent, yet inside the key range, so no SST file can be
/// skipped by its key range alone and only a filter can avoid the read. That is what makes "lookup of missing keys"
/// a meaningful workload.
///
/// Key layout (`keySize` bytes, at least 8, or 16 with prefixes):
///
/// - without [Builder#keysPerPrefix(int)]: `index` as 8 bytes big-endian, then `'0'` padding;
/// - with it: `index / keysPerPrefix` as the 8-byte prefix, then `index` as 8 bytes, then padding. Pair it with
///   `SliceTransform.newFixedPrefix(PREFIX_LENGTH)` to exercise prefix seeks and prefix bloom filters.
///
/// Values are `valueSize` bytes generated from `seed` and the index, so [#value(long)] can recompute what any key
/// holds. [Builder#compressionRatio(double)] works like `db_bench --compression_ratio`: that fraction of each value is
/// random, the rest repeats it, so a compressor shrinks values to about that ratio.
///
/// ```java
/// var dataset = Dataset.builder().numKeys(1_000_000).keySize(16).valueSize(100).order(Order.RANDOM).build();
/// try (var options = Options.newOptions().setCreateIfMissing(true);
///      var db = RocksDB.openReadWrite(dir, options)) {
///     dataset.load(db);
/// }
/// ```
public final class Dataset {

    /// Length of the key prefix written when [Builder#keysPerPrefix(int)] is set.
    public static final int PREFIX_LENGTH = 8;

    /// Order in which [#load(ReadWriteDB)] writes keys.
    public enum Order {
        /// Ascending key order, like `db_bench fillseq`: memtables flush to non-overlapping files.
        SEQUENTIAL,
        /// A random permutation of the keys, like `db_bench fillrandom`: flushed files overlap and compaction works.
        RANDOM
    }

    /// How [#load(ReadWriteDB)] gets the data into the database.
    public enum LoadMode {
        /// `WriteBatch`es through the memtable (WAL disabled), then a flush: the realistic write path.
        PUT,
        /// One sorted SST file written with `SstFileWriter` and ingested: fastest, lands in the bottommost level,
        /// ignores [Order].
        INGEST
    }

    private final long numKeys;
    private final int keySize;
    private final int valueSize;
    private final double compressionRatio;
    private final int keysPerPrefix;
    private final Order order;
    private final LoadMode loadMode;
    private final boolean compact;
    private final long seed;

    private Dataset(Builder builder) {
        this.numKeys = builder.numKeys;
        this.keySize = builder.keySize;
        this.valueSize = builder.valueSize;
        this.compressionRatio = builder.compressionRatio;
        this.keysPerPrefix = builder.keysPerPrefix;
        this.order = builder.order;
        this.loadMode = builder.loadMode;
        this.compact = builder.compact;
        this.seed = builder.seed;
    }

    /// Starts describing a dataset: 100,000 keys of 16 bytes, 100-byte values half compressible, sequential, loaded
    /// with puts, no final compaction, seed 42.
    ///
    /// @return a new builder
    public static Builder builder() {
        return new Builder();
    }

    /// @return the number of keys [#load(ReadWriteDB)] writes
    public long numKeys() {
        return numKeys;
    }

    /// @return the number of keys sharing one prefix, or 0 when keys have no prefix
    public int keysPerPrefix() {
        return keysPerPrefix;
    }

    /// @return the approximate logical size of the data, keys plus values, before compression
    public MemorySize rawSize() {
        return MemorySize.ofBytes(numKeys * (keySize + valueSize));
    }

    /// The `i`-th key that [#load(ReadWriteDB)] writes.
    ///
    /// @param i the key number, `0 <= i < numKeys`
    /// @return the encoded key
    public byte[] key(long i) {
        return encode(2 * Objects.checkIndex(i, numKeys));
    }

    /// A key that is never written, sorting between `key(i)` and `key(i + 1)`.
    ///
    /// @param i the key number, `0 <= i < numKeys`
    /// @return an absent key inside the key range
    public byte[] missingKey(long i) {
        return encode(2 * Objects.checkIndex(i, numKeys) + 1);
    }

    /// The first key of the `p`-th prefix group, or the prefix itself as a seek target.
    ///
    /// @param p the prefix number
    /// @return the [#PREFIX_LENGTH]-byte prefix
    public byte[] prefix(long p) {
        if (keysPerPrefix == 0) {
            throw new IllegalStateException("dataset has no prefixes: set keysPerPrefix");
        }
        return ByteBuffer.allocate(PREFIX_LENGTH).putLong(p).array();
    }

    /// The value stored under `key(i)`.
    ///
    /// @param i the key number
    /// @return the value bytes, recomputed from the seed
    public byte[] value(long i) {
        byte[] value = new byte[valueSize];
        var random = new SplittableRandom(mix(seed, i));
        int randomBytes = Math.max(1, (int) Math.round(valueSize * compressionRatio));
        for (int b = 0; b < randomBytes && b < valueSize; b++) {
            value[b] = (byte) random.nextInt(256);
        }
        for (int b = randomBytes; b < valueSize; b++) {
            value[b] = value[b % randomBytes];
        }
        return value;
    }

    /// Stafford's mix13 finalizer over `seed` and `i`. Seeding with something like `seed ^ i * GOLDEN_GAMMA` instead
    /// would hand value `i + 1` the stream of value `i` shifted by one draw: that constant is exactly the step
    /// `SplittableRandom` adds to its own seed, so neighboring values would overlap and compress.
    private static long mix(long seed, long i) {
        long z = seed * 0xBF58476D1CE4E5B9L + i;
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        return z ^ (z >>> 31);
    }

    private byte[] encode(long index) {
        ByteBuffer key = ByteBuffer.allocate(keySize);
        if (keysPerPrefix > 0) {
            key.putLong(index / 2 / keysPerPrefix);
        }
        key.putLong(index);
        while (key.hasRemaining()) {
            key.put((byte) '0');
        }
        return key.array();
    }

    /// Writes every key into `db`, then flushes (and compacts, if requested), so reads hit SST files rather than the
    /// memtable.
    ///
    /// [LoadMode#INGEST] stages its SST file in a temporary directory, deleted once ingested.
    ///
    /// @param db the database to fill
    public void load(ReadWriteDB db) {
        switch (loadMode) {
            case PUT -> loadWithPuts(db);
            case INGEST -> loadWithIngest(db);
        }
        try (var flushOptions = FlushOptions.newFlushOptions().setWait(true)) {
            db.flush(flushOptions);
        }
        if (compact) {
            db.compactRange();
        }
    }

    private void loadWithPuts(ReadWriteDB db) {
        int batchSize = 1_000;
        try (var writeOptions = WriteOptions.newWriteOptions().setDisableWal(true);
             var batch = WriteBatch.create()) {
            long pending = 0;
            for (long n = 0; n < numKeys; n++) {
                long i = order == Order.SEQUENTIAL ? n : permute(n);
                batch.put(key(i), value(i));
                if (++pending == batchSize) {
                    db.write(writeOptions, batch);
                    batch.clear();
                    pending = 0;
                }
            }
            if (pending > 0) {
                db.write(writeOptions, batch);
            }
        }
    }

    private void loadWithIngest(ReadWriteDB db) {
        try {
            Path dir = Files.createTempDirectory("dataset-ingest");
            Path sst = dir.resolve("dataset.sst");
            try (var options = Options.newOptions();
                 var writer = SstFileWriter.newSstFileWriter(options)) {
                writer.open(sst);
                for (long i = 0; i < numKeys; i++) {
                    writer.put(key(i), value(i));
                }
                writer.finish();
            }
            db.ingestExternalFile(sst);
            Files.deleteIfExists(sst);
            Files.deleteIfExists(dir);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /// A bijection on `[0, numKeys)`, so a random order visits every key exactly once without materializing a shuffled
    /// array: an affine map with an odd multiplier and a right xorshift are each invertible modulo the next power of
    /// two, and cycle-walking until the result is in range keeps it a bijection on the smaller domain.
    private long permute(long n) {
        int bits = Math.max(1, 64 - Long.numberOfLeadingZeros(numKeys - 1));
        long mask = bits == 64 ? -1L : (1L << bits) - 1;
        long multiplier = (seed * 2 + 1) * 0x9E3779B97F4A7C15L | 1;
        long x = n;
        do {
            x = (x * multiplier + seed) & mask;
            x ^= x >>> (bits / 2 + 1);
        } while (x >= numKeys);
        return x;
    }

    /// Configures a [Dataset].
    public static final class Builder {

        private long numKeys;
        private int keySize;
        private int valueSize;
        private double compressionRatio;
        private int keysPerPrefix;
        private Order order;
        private LoadMode loadMode;
        private boolean compact;
        private long seed;

        private Builder() {
            this.numKeys = 100_000;
            this.keySize = 16;
            this.valueSize = 100;
            this.compressionRatio = 0.5;
            this.keysPerPrefix = 0;
            this.order = Order.SEQUENTIAL;
            this.loadMode = LoadMode.PUT;
            this.compact = false;
            this.seed = 42;
        }

        /// @param numKeys how many keys to write, like `db_bench --num`
        /// @return this builder
        public Builder numKeys(long numKeys) {
            if (numKeys <= 0) {
                throw new IllegalArgumentException("numKeys must be positive: " + numKeys);
            }
            this.numKeys = numKeys;
            return this;
        }

        /// @param keySize bytes per key, like `db_bench --key_size`: at least 8, or 16 with prefixes
        /// @return this builder
        public Builder keySize(int keySize) {
            this.keySize = keySize;
            return this;
        }

        /// @param valueSize bytes per value, like `db_bench --value_size`
        /// @return this builder
        public Builder valueSize(int valueSize) {
            if (valueSize <= 0) {
                throw new IllegalArgumentException("valueSize must be positive: " + valueSize);
            }
            this.valueSize = valueSize;
            return this;
        }

        /// @param compressionRatio fraction of each value that is random, `(0, 1]`, like `db_bench --compression_ratio`
        /// @return this builder
        public Builder compressionRatio(double compressionRatio) {
            if (!(compressionRatio > 0 && compressionRatio <= 1)) {
                throw new IllegalArgumentException("compressionRatio must be in (0, 1]: " + compressionRatio);
            }
            this.compressionRatio = compressionRatio;
            return this;
        }

        /// @param keysPerPrefix consecutive keys sharing one [#PREFIX_LENGTH]-byte prefix, like
        ///                      `db_bench --keys_per_prefix`; 0 for no prefix
        /// @return this builder
        public Builder keysPerPrefix(int keysPerPrefix) {
            this.keysPerPrefix = keysPerPrefix;
            return this;
        }

        /// @param order the write order
        /// @return this builder
        public Builder order(Order order) {
            this.order = Objects.requireNonNull(order, "order");
            return this;
        }

        /// @param loadMode how the data gets into the database
        /// @return this builder
        public Builder loadMode(LoadMode loadMode) {
            this.loadMode = Objects.requireNonNull(loadMode, "loadMode");
            return this;
        }

        /// @param compact whether [Dataset#load(ReadWriteDB)] ends with a full `compactRange()`
        /// @return this builder
        public Builder compact(boolean compact) {
            this.compact = compact;
            return this;
        }

        /// @param seed seed for values and the random order
        /// @return this builder
        public Builder seed(long seed) {
            this.seed = seed;
            return this;
        }

        /// @return the dataset
        /// @throws IllegalArgumentException if the key size cannot hold the key layout
        public Dataset build() {
            int minKeySize = keysPerPrefix > 0 ? PREFIX_LENGTH + 8 : 8;
            if (keySize < minKeySize) {
                throw new IllegalArgumentException("keySize must be at least " + minKeySize + ": " + keySize);
            }
            return new Dataset(this);
        }
    }
}
