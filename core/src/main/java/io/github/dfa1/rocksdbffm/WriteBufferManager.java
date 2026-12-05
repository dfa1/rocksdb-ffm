package io.github.dfa1.rocksdbffm;

import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.lang.invoke.MethodHandle;
import java.util.Objects;

/// FFM wrapper for `rocksdb_write_buffer_manager_t`.
///
/// Controls the memory budget for write buffers across multiple column families
/// and databases. Enables shared write-buffer memory management.
///
/// ```
/// try (var wbm = WriteBufferManager.create(MemorySize.ofMB(100), false);
///      var opts = Options.newOptions()
///          .setCreateIfMissing(true)
///          .setWriteBufferManager(wbm)) {
///     try (var db = RocksDB.openReadWrite(path, opts)) {
///         // use db
///     }
/// }
/// ```
///
/// The write buffer manager uses shared ownership: passing it to [Options#setWriteBufferManager]
/// does not transfer ownership — both objects may be closed independently.
public final class WriteBufferManager extends NativeObject {

    /// `rocksdb_write_buffer_manager_t* rocksdb_write_buffer_manager_create(size_t buffer_size, bool allow_stall);`
    private static final MethodHandle MH_CREATE = NativeLibrary.downcall(
        "rocksdb_write_buffer_manager_create", FunctionDescriptor.of(ValueLayout.ADDRESS, NativeCalls.SIZE_T, ValueLayout.JAVA_BYTE)
    );
    /// `rocksdb_write_buffer_manager_t* rocksdb_write_buffer_manager_create_with_cache(size_t buffer_size, const rocksdb_cache_t* cache, bool allow_stall);`
    private static final MethodHandle MH_CREATE_WITH_CACHE = NativeLibrary.downcall(
        "rocksdb_write_buffer_manager_create_with_cache", FunctionDescriptor.of(ValueLayout.ADDRESS, NativeCalls.SIZE_T, ValueLayout.ADDRESS, ValueLayout.JAVA_BYTE)
    );
    /// `void rocksdb_write_buffer_manager_destroy(rocksdb_write_buffer_manager_t* wbm);`
    private static final MethodHandle MH_DESTROY = NativeLibrary.downcall(
        "rocksdb_write_buffer_manager_destroy", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS)
    );
    /// `bool rocksdb_write_buffer_manager_enabled(rocksdb_write_buffer_manager_t* wbm);`
    private static final MethodHandle MH_ENABLED = NativeLibrary.downcall(
        "rocksdb_write_buffer_manager_enabled", FunctionDescriptor.of(ValueLayout.JAVA_BYTE, ValueLayout.ADDRESS)
    );
    /// `bool rocksdb_write_buffer_manager_cost_to_cache(rocksdb_write_buffer_manager_t* wbm);`
    private static final MethodHandle MH_COST_TO_CACHE = NativeLibrary.downcall(
        "rocksdb_write_buffer_manager_cost_to_cache", FunctionDescriptor.of(ValueLayout.JAVA_BYTE, ValueLayout.ADDRESS)
    );
    /// `size_t rocksdb_write_buffer_manager_memory_usage(rocksdb_write_buffer_manager_t* wbm);`
    private static final MethodHandle MH_MEMORY_USAGE = NativeLibrary.downcall(
        "rocksdb_write_buffer_manager_memory_usage", FunctionDescriptor.of(NativeCalls.SIZE_T, ValueLayout.ADDRESS)
    );
    /// `size_t rocksdb_write_buffer_manager_mutable_memtable_memory_usage(rocksdb_write_buffer_manager_t* wbm);`
    private static final MethodHandle MH_MUTABLE_MEMTABLE_MEMORY_USAGE = NativeLibrary.downcall(
        "rocksdb_write_buffer_manager_mutable_memtable_memory_usage", FunctionDescriptor.of(NativeCalls.SIZE_T, ValueLayout.ADDRESS)
    );
    /// `size_t rocksdb_write_buffer_manager_dummy_entries_in_cache_usage(rocksdb_write_buffer_manager_t* wbm);`
    private static final MethodHandle MH_DUMMY_ENTRIES_IN_CACHE_USAGE = NativeLibrary.downcall(
        "rocksdb_write_buffer_manager_dummy_entries_in_cache_usage", FunctionDescriptor.of(NativeCalls.SIZE_T, ValueLayout.ADDRESS)
    );
    /// `size_t rocksdb_write_buffer_manager_buffer_size(rocksdb_write_buffer_manager_t* wbm);`
    private static final MethodHandle MH_BUFFER_SIZE = NativeLibrary.downcall(
        "rocksdb_write_buffer_manager_buffer_size", FunctionDescriptor.of(NativeCalls.SIZE_T, ValueLayout.ADDRESS)
    );
    /// `void rocksdb_write_buffer_manager_set_buffer_size(rocksdb_write_buffer_manager_t* wbm, size_t new_size);`
    private static final MethodHandle MH_SET_BUFFER_SIZE = NativeLibrary.downcall(
        "rocksdb_write_buffer_manager_set_buffer_size", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, NativeCalls.SIZE_T)
    );
    /// `void rocksdb_write_buffer_manager_set_allow_stall(rocksdb_write_buffer_manager_t* wbm, bool new_allow_stall);`
    private static final MethodHandle MH_SET_ALLOW_STALL = NativeLibrary.downcall(
        "rocksdb_write_buffer_manager_set_allow_stall", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.JAVA_BYTE)
    );
    /// `rocksdb_write_buffer_manager_t* rocksdb_write_buffer_manager_create_with_policy(size_t buffer_size, bool allow_stall, int flush_policy);`
    private static final MethodHandle MH_CREATE_WITH_POLICY = NativeLibrary.downcall(
        "rocksdb_write_buffer_manager_create_with_policy", FunctionDescriptor.of(ValueLayout.ADDRESS, NativeCalls.SIZE_T, ValueLayout.JAVA_BYTE, ValueLayout.JAVA_INT)
    );
    /// `rocksdb_write_buffer_manager_t* rocksdb_write_buffer_manager_create_with_cache_and_policy(size_t buffer_size, const rocksdb_cache_t* cache, bool allow_stall, int flush_policy);`
    private static final MethodHandle MH_CREATE_WITH_CACHE_AND_POLICY = NativeLibrary.downcall(
        "rocksdb_write_buffer_manager_create_with_cache_and_policy", FunctionDescriptor.of(ValueLayout.ADDRESS, NativeCalls.SIZE_T, ValueLayout.ADDRESS, ValueLayout.JAVA_BYTE, ValueLayout.JAVA_INT)
    );
    /// `int rocksdb_write_buffer_manager_flush_policy(rocksdb_write_buffer_manager_t* wbm);`
    private static final MethodHandle MH_FLUSH_POLICY = NativeLibrary.downcall(
        "rocksdb_write_buffer_manager_flush_policy", FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.ADDRESS)
    );
    /// `void rocksdb_write_buffer_manager_set_flush_policy(rocksdb_write_buffer_manager_t* wbm, int flush_policy);`
    private static final MethodHandle MH_SET_FLUSH_POLICY = NativeLibrary.downcall(
        "rocksdb_write_buffer_manager_set_flush_policy", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.JAVA_INT)
    );

    /// Policy choosing which memtable is flushed once the shared write-buffer budget is hit.
    public enum FlushPolicy {
        /// Flush the oldest mutable memtable; the historical default.
        OLDEST(0),
        /// Flush the largest mutable memtable of the current database.
        LARGEST(1),
        /// Flush the database that would reclaim the most memory among all databases sharing this manager.
        LARGEST_ACROSS_DBS(2);

        final int value;

        FlushPolicy(int value) {
            this.value = value;
        }

        static FlushPolicy fromValue(int value) {
            return switch (value) {
                case 0 -> OLDEST;
                case 1 -> LARGEST;
                case 2 -> LARGEST_ACROSS_DBS;
                default -> throw new IllegalArgumentException("Unknown FlushPolicy value: " + value);
            };
        }
    }

    private WriteBufferManager(MemorySegment ptr) {
        super(ptr);
    }

    /// Creates a write buffer manager with the specified buffer size and stall behavior.
    ///
    /// A `bufferBytes` of [MemorySize#ZERO] means "no limit": memtable memory is not capped,
    /// [#isEnabled()] returns `false` and [#memoryUsage()] is not tracked.
    ///
    /// @param bufferBytes total memory budget for write buffers; [MemorySize#ZERO] for no limit
    /// @param allowStall  whether to stall writes once memory usage exceeds `bufferBytes`,
    ///                    until flushes bring it back down
    /// @return a new [WriteBufferManager]; caller must close it
    public static WriteBufferManager create(MemorySize bufferBytes, boolean allowStall) {
        Objects.requireNonNull(bufferBytes, "bufferBytes must not be null");
        try {
            MemorySegment ptr = (MemorySegment) MH_CREATE.invokeExact(
                    bufferBytes.toBytes(), NativeCalls.toByte(allowStall));
            return new WriteBufferManager(ptr);
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("WriteBufferManager create failed", t);
        }
    }

    /// Creates a write buffer manager that also charges memtable memory to `cache`, by
    /// inserting dummy entries sized to the memtables' allocations.
    ///
    /// Passing the DB's block cache is the typical use: memtables and cached blocks then
    /// share a single memory budget, at the cost of memtable growth evicting cached blocks.
    /// A `bufferBytes` of [MemorySize#ZERO] still charges the cache but does not cap memtable
    /// memory or trigger flushes ([#isEnabled()] returns `false`, [#costToCache()] `true`).
    ///
    /// @param bufferBytes total memory budget for write buffers; [MemorySize#ZERO] for no limit
    /// @param cache       cache to charge memtable memory to (shared, ownership not transferred)
    /// @param allowStall  whether to stall writes once memory usage exceeds `bufferBytes`,
    ///                    until flushes bring it back down
    /// @return a new [WriteBufferManager]; caller must close it
    public static WriteBufferManager createWithCache(MemorySize bufferBytes, Cache cache, boolean allowStall) {
        Objects.requireNonNull(bufferBytes, "bufferBytes must not be null");
        Objects.requireNonNull(cache, "cache must not be null");
        try {
            MemorySegment ptr = (MemorySegment) MH_CREATE_WITH_CACHE.invokeExact(
                    bufferBytes.toBytes(), cache.ptr(), NativeCalls.toByte(allowStall));
            return new WriteBufferManager(ptr);
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("WriteBufferManager createWithCache failed", t);
        }
    }

    /// Creates a write buffer manager with an explicit [FlushPolicy].
    ///
    /// @param bufferBytes total memory budget for write buffers; [MemorySize#ZERO] for no limit
    /// @param allowStall  whether to stall writes once memory usage exceeds `bufferBytes`
    /// @param flushPolicy which memtable to flush once the budget is hit
    /// @return a new [WriteBufferManager]; caller must close it
    public static WriteBufferManager create(MemorySize bufferBytes, boolean allowStall, FlushPolicy flushPolicy) {
        Objects.requireNonNull(bufferBytes, "bufferBytes must not be null");
        Objects.requireNonNull(flushPolicy, "flushPolicy must not be null");
        try {
            MemorySegment ptr = (MemorySegment) MH_CREATE_WITH_POLICY.invokeExact(
                    bufferBytes.toBytes(), NativeCalls.toByte(allowStall), flushPolicy.value);
            return new WriteBufferManager(ptr);
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("WriteBufferManager create failed", t);
        }
    }

    /// Creates a write buffer manager that also charges memtable memory to `cache`,
    /// with an explicit [FlushPolicy].
    ///
    /// @param bufferBytes total memory budget for write buffers; [MemorySize#ZERO] for no limit
    /// @param cache       cache to charge memtable memory to (shared, ownership not transferred)
    /// @param allowStall  whether to stall writes once memory usage exceeds `bufferBytes`
    /// @param flushPolicy which memtable to flush once the budget is hit
    /// @return a new [WriteBufferManager]; caller must close it
    public static WriteBufferManager createWithCache(MemorySize bufferBytes, Cache cache, boolean allowStall,
            FlushPolicy flushPolicy) {
        Objects.requireNonNull(bufferBytes, "bufferBytes must not be null");
        Objects.requireNonNull(cache, "cache must not be null");
        Objects.requireNonNull(flushPolicy, "flushPolicy must not be null");
        try {
            MemorySegment ptr = (MemorySegment) MH_CREATE_WITH_CACHE_AND_POLICY.invokeExact(
                    bufferBytes.toBytes(), cache.ptr(), NativeCalls.toByte(allowStall), flushPolicy.value);
            return new WriteBufferManager(ptr);
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("WriteBufferManager createWithCache failed", t);
        }
    }

    /// Returns whether memtable memory is capped, i.e. the buffer size is greater than zero.
    ///
    /// @return `true` if a non-zero buffer size is set, `false` otherwise
    public boolean isEnabled() {
        return NativeFields.getBoolean(MH_ENABLED, ptr());
    }

    /// Returns whether memtable memory is charged to a cache (see [#createWithCache(MemorySize, Cache, boolean)]).
    ///
    /// @return `true` if created with a cache, `false` otherwise
    public boolean costToCache() {
        return NativeFields.getBoolean(MH_COST_TO_CACHE, ptr());
    }

    /// Returns the total memory used by memtables. Only meaningful when [#isEnabled()].
    ///
    /// @return memtable memory usage
    public MemorySize memoryUsage() {
        return NativeFields.getMemorySize(MH_MEMORY_USAGE, ptr());
    }

    /// Returns the memory usage of mutable memtables.
    ///
    /// @return mutable memtable memory usage in bytes
    public MemorySize mutableMemtableMemoryUsage() {
        return NativeFields.getMemorySize(MH_MUTABLE_MEMTABLE_MEMORY_USAGE, ptr());
    }

    /// Returns the memory usage of dummy entries in cache.
    ///
    /// @return dummy entries memory usage in bytes
    public MemorySize dummyEntriesInCacheUsage() {
        return NativeFields.getMemorySize(MH_DUMMY_ENTRIES_IN_CACHE_USAGE, ptr());
    }

    /// Returns the configured buffer size.
    ///
    /// @return buffer size in bytes
    public MemorySize bufferSize() {
        return NativeFields.getMemorySize(MH_BUFFER_SIZE, ptr());
    }

    /// Sets the buffer size. Unlike at creation, zero is not allowed: RocksDB requires a
    /// positive size here, and disabling a live manager would corrupt its memory accounting.
    ///
    /// @param newSize new buffer size; must be greater than zero
    /// @return `this` for chaining
    /// @throws IllegalArgumentException if `newSize` is zero
    public WriteBufferManager setBufferSize(MemorySize newSize) {
        Objects.requireNonNull(newSize, "newSize must not be null");
        if (newSize.toBytes() == 0) {
            throw new IllegalArgumentException("newSize must be greater than zero");
        }
        NativeFields.setMemorySize(MH_SET_BUFFER_SIZE, ptr(), newSize);
        return this;
    }

    /// Sets whether writes should be stalled once memory usage exceeds the buffer size.
    /// Turning it off ends any stall in progress.
    ///
    /// @param allowStall whether to allow stalling
    /// @return `this` for chaining
    public WriteBufferManager setAllowStall(boolean allowStall) {
        NativeFields.setBoolean(MH_SET_ALLOW_STALL, ptr(), allowStall);
        return this;
    }

    /// Returns the policy used to choose which memtable to flush once the budget is hit.
    ///
    /// @return the current [FlushPolicy]
    public FlushPolicy getFlushPolicy() {
        return FlushPolicy.fromValue(NativeFields.getInt(MH_FLUSH_POLICY, ptr()));
    }

    /// Changes the flush policy of a live manager.
    ///
    /// @param flushPolicy the new policy
    /// @return `this` for chaining
    public WriteBufferManager setFlushPolicy(FlushPolicy flushPolicy) {
        Objects.requireNonNull(flushPolicy, "flushPolicy must not be null");
        NativeFields.setInt(MH_SET_FLUSH_POLICY, ptr(), flushPolicy.value);
        return this;
    }

    @Override
    protected void tryClose(MemorySegment ptr) throws Throwable {
        MH_DESTROY.invokeExact(ptr);
    }
}
