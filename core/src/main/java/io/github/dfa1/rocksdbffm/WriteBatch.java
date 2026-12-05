package io.github.dfa1.rocksdbffm;

import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.lang.invoke.MethodHandle;
import java.nio.ByteBuffer;

/// FFM wrapper for `rocksdb_writebatch_t`.
/// Accumulates put/delete operations and commits them atomically via `write(WriteBatch)` on the DB.
///
/// Note: `rocksdb_writebatch\put/delete` have no `errptr` — they are infallible at
/// the C level. Only `rocksdb_write` (on the DB) can fail.
public final class WriteBatch extends NativeObject {

    /// `rocksdb_writebatch_t* rocksdb_writebatch_create(void);`
    private static final MethodHandle MH_CREATE = NativeLibrary.downcall(
        "rocksdb_writebatch_create", FunctionDescriptor.of(ValueLayout.ADDRESS)
    );
    /// `void rocksdb_writebatch_destroy(rocksdb_writebatch_t*);`
    private static final MethodHandle MH_DESTROY = NativeLibrary.downcall(
        "rocksdb_writebatch_destroy", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS)
    );
    /// `void rocksdb_writebatch_put(rocksdb_writebatch_t*, const char* key, size_t klen, const char* val, size_t vlen);`
    private static final MethodHandle MH_PUT = NativeLibrary.downcall(
        "rocksdb_writebatch_put", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.ADDRESS, NativeCalls.SIZE_T, ValueLayout.ADDRESS, NativeCalls.SIZE_T)
    );
    /// `void rocksdb_writebatch_delete(rocksdb_writebatch_t*, const char* key, size_t klen);`
    private static final MethodHandle MH_DELETE = NativeLibrary.downcall(
        "rocksdb_writebatch_delete", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.ADDRESS, NativeCalls.SIZE_T)
    );
    /// `void rocksdb_writebatch_merge(rocksdb_writebatch_t*, const char* key, size_t klen, const char* val, size_t vlen);`
    private static final MethodHandle MH_MERGE = NativeLibrary.downcall(
        "rocksdb_writebatch_merge", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.ADDRESS, NativeCalls.SIZE_T, ValueLayout.ADDRESS, NativeCalls.SIZE_T)
    );
    /// `void rocksdb_writebatch_delete_range(rocksdb_writebatch_t* b, const char* start_key, size_t start_key_len, const char* end_key, size_t end_key_len);`
    private static final MethodHandle MH_DELETE_RANGE = NativeLibrary.downcall(
        "rocksdb_writebatch_delete_range", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.ADDRESS, NativeCalls.SIZE_T, ValueLayout.ADDRESS, NativeCalls.SIZE_T)
    );
    /// `void rocksdb_writebatch_put_cf(rocksdb_writebatch_t*, rocksdb_column_family_handle_t* column_family, const char* key, size_t klen, const char* val, size_t vlen);`
    private static final MethodHandle MH_PUT_CF = NativeLibrary.downcall(
        "rocksdb_writebatch_put_cf", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.ADDRESS, NativeCalls.SIZE_T, ValueLayout.ADDRESS, NativeCalls.SIZE_T)
    );
    /// `void rocksdb_writebatch_delete_cf(rocksdb_writebatch_t*, rocksdb_column_family_handle_t* column_family, const char* key, size_t klen);`
    private static final MethodHandle MH_DELETE_CF = NativeLibrary.downcall(
        "rocksdb_writebatch_delete_cf", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.ADDRESS, NativeCalls.SIZE_T)
    );
    /// `void rocksdb_writebatch_merge_cf(rocksdb_writebatch_t*, rocksdb_column_family_handle_t* column_family, const char* key, size_t klen, const char* val, size_t vlen);`
    private static final MethodHandle MH_MERGE_CF = NativeLibrary.downcall(
        "rocksdb_writebatch_merge_cf", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.ADDRESS, NativeCalls.SIZE_T, ValueLayout.ADDRESS, NativeCalls.SIZE_T)
    );
    /// `void rocksdb_writebatch_delete_range_cf(rocksdb_writebatch_t* b, rocksdb_column_family_handle_t* column_family, const char* start_key, size_t start_key_len, const char* end_key, size_t end_key_len);`
    private static final MethodHandle MH_DELETE_RANGE_CF = NativeLibrary.downcall(
        "rocksdb_writebatch_delete_range_cf", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.ADDRESS, NativeCalls.SIZE_T, ValueLayout.ADDRESS, NativeCalls.SIZE_T)
    );
    /// `void rocksdb_writebatch_clear(rocksdb_writebatch_t*);`
    private static final MethodHandle MH_CLEAR = NativeLibrary.downcall(
        "rocksdb_writebatch_clear", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS)
    );
    /// `int rocksdb_writebatch_count(rocksdb_writebatch_t*);`
    private static final MethodHandle MH_COUNT = NativeLibrary.downcall(
        "rocksdb_writebatch_count", FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.ADDRESS)
    );

    private WriteBatch(MemorySegment ptr) {
        super(ptr);
    }

    /// Creates an empty write batch.
    ///
    /// @return a new [WriteBatch]; caller must close it
    public static WriteBatch create() {
        try {
            return new WriteBatch((MemorySegment) MH_CREATE.invokeExact());
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("writebatch create failed", t);
        }
    }

    /// Wraps an existing `rocksdb_writebatch_t*` returned by the C API (e.g. from WAL iteration).
    /// The caller is responsible for ensuring the pointer is valid and not already owned.
    static WriteBatch wrap(MemorySegment ptr) {
        return new WriteBatch(ptr);
    }

    // TODO: experimental zig-like interface => but in the end it could be easier just to allocate the arena as part of the batch
    /// Queues a put using the caller's [Arena] for native allocation. Slow path.
    ///
    /// @param arena arena for native allocations
    /// @param key   key bytes
    /// @param value value bytes
    public void put(Arena arena, byte[] key, byte[] value) {
        try {
            MemorySegment k = NativeCalls.toNative(arena, key);
            MemorySegment v = NativeCalls.toNative(arena, value);
            MH_PUT.invokeExact(ptr(), k, (long) key.length, v, (long) value.length);
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("writebatch put failed", t);
        }
    }

    /// Queues a put. Slow path: copies key/value into native memory.
    ///
    /// @param key   key bytes
    /// @param value value bytes
    public void put(byte[] key, byte[] value) {
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment k = NativeCalls.toNative(arena, key);
            MemorySegment v = NativeCalls.toNative(arena, value);
            MH_PUT.invokeExact(ptr(), k, (long) key.length, v, (long) value.length);
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("writebatch put failed", t);
        }
    }

    /// Queues a put. Zero-copy for direct [ByteBuffer]s.
    ///
    /// @param key   direct [ByteBuffer] containing the key
    /// @param value direct [ByteBuffer] containing the value
    public void put(ByteBuffer key, ByteBuffer value) {
        try {
            MH_PUT.invokeExact(ptr(),
                    MemorySegment.ofBuffer(key), (long) key.remaining(),
                    MemorySegment.ofBuffer(value), (long) value.remaining());
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("writebatch put failed", t);
        }
    }

    /// Queues a put. Zero-copy for [MemorySegment]s.
    ///
    /// @param key   native segment containing the key
    /// @param value native segment containing the value
    public void put(MemorySegment key, MemorySegment value) {
        try {
            MH_PUT.invokeExact(ptr(), key, key.byteSize(), value, value.byteSize());
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("writebatch put failed", t);
        }
    }

    /// Queues a merge operand using the caller's [Arena] for native allocation. Slow path.
    ///
    /// @param arena arena for native allocations
    /// @param key   the key to merge into
    /// @param value the merge operand
    public void merge(Arena arena, byte[] key, byte[] value) {
        merge(NativeCalls.toNative(arena, key), NativeCalls.toNative(arena, value));
    }

    /// Queues a merge operand. Slow path: copies key/value into native memory.
    ///
    /// @param key   the key to merge into
    /// @param value the merge operand
    public void merge(byte[] key, byte[] value) {
        try (Arena arena = Arena.ofConfined()) {
            merge(arena, key, value);
        }
    }

    /// Queues a merge operand. Zero-copy for direct [ByteBuffer]s.
    ///
    /// @param key   direct [ByteBuffer] containing the key
    /// @param value direct [ByteBuffer] containing the merge operand
    public void merge(ByteBuffer key, ByteBuffer value) {
        merge(MemorySegment.ofBuffer(key), MemorySegment.ofBuffer(value));
    }

    /// Queues a merge operand. Zero-copy for [MemorySegment]s.
    ///
    /// @param key   native segment containing the key
    /// @param value native segment containing the merge operand
    public void merge(MemorySegment key, MemorySegment value) {
        try {
            MH_MERGE.invokeExact(ptr(), key, key.byteSize(), value, value.byteSize());
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("writebatch merge failed", t);
        }
    }

    /// Queues a delete tombstone. Slow path: copies the key into native memory.
    ///
    /// @param key key bytes to delete
    public void delete(byte[] key) {
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment k = NativeCalls.toNative(arena, key);
            MH_DELETE.invokeExact(ptr(), k, (long) key.length);
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("writebatch delete failed", t);
        }
    }

    /// Queues a delete tombstone. Zero-copy for direct [ByteBuffer]s.
    ///
    /// @param key direct [ByteBuffer] containing the key to delete
    public void delete(ByteBuffer key) {
        try {
            MH_DELETE.invokeExact(ptr(), MemorySegment.ofBuffer(key), (long) key.remaining());
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("writebatch delete failed", t);
        }
    }

    /// Queues a delete tombstone. Zero-copy for [MemorySegment]s.
    ///
    /// @param key native segment containing the key to delete
    public void delete(MemorySegment key) {
        try {
            MH_DELETE.invokeExact(ptr(), key, key.byteSize());
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("writebatch delete failed", t);
        }
    }

    /// Queues a range tombstone for [`startKey`, `endKey`). Slow path: copies keys.
    ///
    /// @param startKey inclusive start of the deleted range
    /// @param endKey   exclusive end of the deleted range
    public void deleteRange(byte[] startKey, byte[] endKey) {
        try (Arena arena = Arena.ofConfined()) {
            MH_DELETE_RANGE.invokeExact(ptr(),
                    NativeCalls.toNative(arena, startKey), (long) startKey.length,
                    NativeCalls.toNative(arena, endKey), (long) endKey.length);
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("writebatch deleteRange failed", t);
        }
    }

    /// Queues a range tombstone for [`startKey`, `endKey`). Zero-copy for direct buffers.
    ///
    /// @param startKey direct [ByteBuffer] with the inclusive start key
    /// @param endKey   direct [ByteBuffer] with the exclusive end key
    public void deleteRange(ByteBuffer startKey, ByteBuffer endKey) {
        try {
            MH_DELETE_RANGE.invokeExact(ptr(),
                    MemorySegment.ofBuffer(startKey), (long) startKey.remaining(),
                    MemorySegment.ofBuffer(endKey), (long) endKey.remaining());
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("writebatch deleteRange failed", t);
        }
    }

    /// Queues a range tombstone for [`startKey`, `endKey`). Zero-copy.
    ///
    /// @param startKey native segment with the inclusive start key
    /// @param endKey   native segment with the exclusive end key
    public void deleteRange(MemorySegment startKey, MemorySegment endKey) {
        try {
            MH_DELETE_RANGE.invokeExact(ptr(),
                    startKey, startKey.byteSize(),
                    endKey, endKey.byteSize());
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("writebatch deleteRange failed", t);
        }
    }

    // -----------------------------------------------------------------------
    // Column family overloads
    // -----------------------------------------------------------------------

    /// Queues a put into `cf`. Slow path: copies key/value into native memory.
    ///
    /// @param cf    target column family
    /// @param key   key bytes
    /// @param value value bytes
    public void put(ColumnFamilyHandle cf, byte[] key, byte[] value) {
        try (Arena arena = Arena.ofConfined()) {
            MH_PUT_CF.invokeExact(ptr(), cf.ptr(),
                    NativeCalls.toNative(arena, key), (long) key.length,
                    NativeCalls.toNative(arena, value), (long) value.length);
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("writebatch put_cf failed", t);
        }
    }

    /// Queues a put into `cf`. Zero-copy for direct [ByteBuffer]s.
    ///
    /// @param cf    target column family
    /// @param key   direct [ByteBuffer] containing the key
    /// @param value direct [ByteBuffer] containing the value
    public void put(ColumnFamilyHandle cf, ByteBuffer key, ByteBuffer value) {
        try {
            MH_PUT_CF.invokeExact(ptr(), cf.ptr(),
                    MemorySegment.ofBuffer(key), (long) key.remaining(),
                    MemorySegment.ofBuffer(value), (long) value.remaining());
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("writebatch put_cf failed", t);
        }
    }

    /// Queues a put into `cf`. Zero-copy for [MemorySegment]s.
    ///
    /// @param cf    target column family
    /// @param key   native segment containing the key
    /// @param value native segment containing the value
    public void put(ColumnFamilyHandle cf, MemorySegment key, MemorySegment value) {
        try {
            MH_PUT_CF.invokeExact(ptr(), cf.ptr(),
                    key, key.byteSize(), value, value.byteSize());
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("writebatch put_cf failed", t);
        }
    }

    /// Queues a merge operand into `cf`. Slow path: copies key/value into native memory.
    ///
    /// @param cf    target column family
    /// @param key   the key to merge into
    /// @param value the merge operand
    public void merge(ColumnFamilyHandle cf, byte[] key, byte[] value) {
        try (Arena arena = Arena.ofConfined()) {
            merge(cf, NativeCalls.toNative(arena, key), NativeCalls.toNative(arena, value));
        }
    }

    /// Queues a merge operand into `cf`. Zero-copy for direct [ByteBuffer]s.
    ///
    /// @param cf    target column family
    /// @param key   direct [ByteBuffer] containing the key
    /// @param value direct [ByteBuffer] containing the merge operand
    public void merge(ColumnFamilyHandle cf, ByteBuffer key, ByteBuffer value) {
        merge(cf, MemorySegment.ofBuffer(key), MemorySegment.ofBuffer(value));
    }

    /// Queues a merge operand into `cf`. Zero-copy for [MemorySegment]s.
    ///
    /// @param cf    target column family
    /// @param key   native segment containing the key
    /// @param value native segment containing the merge operand
    public void merge(ColumnFamilyHandle cf, MemorySegment key, MemorySegment value) {
        try {
            MH_MERGE_CF.invokeExact(ptr(), cf.ptr(),
                    key, key.byteSize(), value, value.byteSize());
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("writebatch merge_cf failed", t);
        }
    }

    /// Queues a delete from `cf`. Slow path: copies the key into native memory.
    ///
    /// @param cf  column family to delete from
    /// @param key key bytes to delete
    public void delete(ColumnFamilyHandle cf, byte[] key) {
        try (Arena arena = Arena.ofConfined()) {
            MH_DELETE_CF.invokeExact(ptr(), cf.ptr(),
                    NativeCalls.toNative(arena, key), (long) key.length);
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("writebatch delete_cf failed", t);
        }
    }

    /// Queues a delete from `cf`. Zero-copy for direct [ByteBuffer]s.
    ///
    /// @param cf  column family to delete from
    /// @param key direct [ByteBuffer] containing the key to delete
    public void delete(ColumnFamilyHandle cf, ByteBuffer key) {
        try {
            MH_DELETE_CF.invokeExact(ptr(), cf.ptr(),
                    MemorySegment.ofBuffer(key), (long) key.remaining());
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("writebatch delete_cf failed", t);
        }
    }

    /// Queues a delete from `cf`. Zero-copy for [MemorySegment]s.
    ///
    /// @param cf  column family to delete from
    /// @param key native segment containing the key to delete
    public void delete(ColumnFamilyHandle cf, MemorySegment key) {
        try {
            MH_DELETE_CF.invokeExact(ptr(), cf.ptr(), key, key.byteSize());
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("writebatch delete_cf failed", t);
        }
    }

    /// Queues a range tombstone [`startKey`, `endKey`) in `cf`. Slow path.
    ///
    /// @param cf       column family to delete from
    /// @param startKey inclusive start of the deleted range
    /// @param endKey   exclusive end of the deleted range
    public void deleteRange(ColumnFamilyHandle cf, byte[] startKey, byte[] endKey) {
        try (Arena arena = Arena.ofConfined()) {
            MH_DELETE_RANGE_CF.invokeExact(ptr(), cf.ptr(),
                    NativeCalls.toNative(arena, startKey), (long) startKey.length,
                    NativeCalls.toNative(arena, endKey), (long) endKey.length);
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("writebatch deleteRange_cf failed", t);
        }
    }

    /// Queues a range tombstone [`startKey`, `endKey`) in `cf`. Zero-copy for direct buffers.
    ///
    /// @param cf       column family to delete from
    /// @param startKey direct [ByteBuffer] with the inclusive start key
    /// @param endKey   direct [ByteBuffer] with the exclusive end key
    public void deleteRange(ColumnFamilyHandle cf, ByteBuffer startKey, ByteBuffer endKey) {
        try {
            MH_DELETE_RANGE_CF.invokeExact(ptr(), cf.ptr(),
                    MemorySegment.ofBuffer(startKey), (long) startKey.remaining(),
                    MemorySegment.ofBuffer(endKey), (long) endKey.remaining());
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("writebatch deleteRange_cf failed", t);
        }
    }

    /// Queues a range tombstone [`startKey`, `endKey`) in `cf`. Zero-copy.
    ///
    /// @param cf       column family to delete from
    /// @param startKey native segment with the inclusive start key
    /// @param endKey   native segment with the exclusive end key
    public void deleteRange(ColumnFamilyHandle cf, MemorySegment startKey, MemorySegment endKey) {
        try {
            MH_DELETE_RANGE_CF.invokeExact(ptr(), cf.ptr(),
                    startKey, startKey.byteSize(), endKey, endKey.byteSize());
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("writebatch deleteRange_cf failed", t);
        }
    }

    /// Removes all queued mutations from this batch.
    public void clear() {
        try {
            MH_CLEAR.invokeExact(ptr());
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("writebatch clear failed", t);
        }
    }

    /// Returns the number of mutations currently queued in this batch.
    ///
    /// @return number of queued mutations
    public int count() {
        try {
            return (int) MH_COUNT.invokeExact(ptr());
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("writebatch count failed", t);
        }
    }

    @Override
    protected void tryClose(MemorySegment ptr) throws Throwable {
        MH_DESTROY.invokeExact(ptr);
    }

}
