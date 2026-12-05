package io.github.dfa1.rocksdbffm;

import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.lang.invoke.MethodHandle;

/// HyperClock block cache (`rocksdb_cache_t`).
///
/// A lock-free cache with better multi-threaded scalability than LRU. Requires an
/// `estimatedEntryCharge` hint: the expected average size of a cached block. Use
/// [MemorySize#ZERO] to let RocksDB pick a default.
///
/// ```
/// try (HyperClockCache cache = HyperClockCache.newHyperClockCache(
///         MemorySize.ofMB(256), MemorySize.ofKB(8))) {
///     BlockBasedTableOptions tbl = BlockBasedTableOptions.newBlockBasedTableOptions()
///         .setBlockCache(cache);
///     ...
/// }
/// ```
public final class HyperClockCache extends Cache {

    /// `rocksdb_hyper_clock_cache_options_t* rocksdb_hyper_clock_cache_options_create(size_t capacity, size_t estimated_entry_charge);`
    private static final MethodHandle MH_OPTS_CREATE = NativeLibrary.downcall(
        "rocksdb_hyper_clock_cache_options_create", FunctionDescriptor.of(ValueLayout.ADDRESS, NativeCalls.SIZE_T, NativeCalls.SIZE_T)
    );
    /// `void rocksdb_hyper_clock_cache_options_destroy(rocksdb_hyper_clock_cache_options_t*);`
    private static final MethodHandle MH_OPTS_DESTROY = NativeLibrary.downcall(
        "rocksdb_hyper_clock_cache_options_destroy", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS)
    );
    /// `void rocksdb_hyper_clock_cache_options_set_num_shard_bits(rocksdb_hyper_clock_cache_options_t*, int);`
    private static final MethodHandle MH_OPTS_SET_NUM_SHARD_BITS = NativeLibrary.downcall(
        "rocksdb_hyper_clock_cache_options_set_num_shard_bits", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.JAVA_INT)
    );
    /// `rocksdb_cache_t* rocksdb_cache_create_hyper_clock(size_t capacity, size_t estimated_entry_charge);`
    private static final MethodHandle MH_CREATE = NativeLibrary.downcall(
        "rocksdb_cache_create_hyper_clock", FunctionDescriptor.of(ValueLayout.ADDRESS, NativeCalls.SIZE_T, NativeCalls.SIZE_T)
    );
    /// `rocksdb_cache_t* rocksdb_cache_create_hyper_clock_opts(const rocksdb_hyper_clock_cache_options_t*);`
    private static final MethodHandle MH_CREATE_OPTS = NativeLibrary.downcall(
        "rocksdb_cache_create_hyper_clock_opts", FunctionDescriptor.of(ValueLayout.ADDRESS, ValueLayout.ADDRESS)
    );

    private HyperClockCache(MemorySegment ptr) {
        super(ptr);
    }

    /// Creates a HyperClockCache.
    ///
    /// @param capacity             total cache capacity
    /// @param estimatedEntryCharge expected average size of a cached block; use
    ///                              [MemorySize#ZERO] to let RocksDB choose
    /// @return a new [HyperClockCache]; caller must close it
    public static HyperClockCache newHyperClockCache(
            MemorySize capacity, MemorySize estimatedEntryCharge) {
        try {
            return new HyperClockCache((MemorySegment) MH_CREATE.invokeExact(
                    capacity.toBytes(), estimatedEntryCharge.toBytes()));
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("HyperClockCache create failed", t);
        }
    }

    /// Creates a HyperClockCache with an explicit shard count.
    ///
    /// @param capacity             total cache capacity
    /// @param estimatedEntryCharge expected average size of a cached block; use
    ///                              [MemorySize#ZERO] to let RocksDB choose
    /// @param numShardBits         number of shard bits (`shards = 1 << numShardBits`);
    ///                              pass `-1` to let RocksDB choose automatically
    /// @return a new [HyperClockCache]; caller must close it
    public static HyperClockCache newHyperClockCache(
            MemorySize capacity, MemorySize estimatedEntryCharge, int numShardBits) {
        try (var opts = new HyperClockCacheOptions((MemorySegment) MH_OPTS_CREATE.invokeExact(
                capacity.toBytes(), estimatedEntryCharge.toBytes()))) {
            MH_OPTS_SET_NUM_SHARD_BITS.invokeExact(opts.ptr(), numShardBits);
            return new HyperClockCache((MemorySegment) MH_CREATE_OPTS.invokeExact(opts.ptr()));
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("HyperClockCache create failed", t);
        }
    }

    /// Scratch `rocksdb_hyper_clock_cache_options_t` used only inside
    /// [#newHyperClockCache(MemorySize, MemorySize, int)]: `rocksdb_cache_create_hyper_clock_opts`
    /// copies it by value, so it is destroyed as soon as the cache exists.
    private static final class HyperClockCacheOptions extends NativeObject {

        private HyperClockCacheOptions(MemorySegment ptr) {
            super(ptr);
        }

        @Override
        protected void tryClose(MemorySegment ptr) throws Throwable {
            MH_OPTS_DESTROY.invokeExact(ptr);
        }
    }
}
