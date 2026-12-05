package io.github.dfa1.rocksdbffm;

import javax.annotation.CheckReturnValue;
import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.lang.invoke.MethodHandle;
import java.nio.ByteBuffer;

/// FFM wrapper for `rocksdb_transaction_t`.
///
/// Obtained via [TransactionDB#beginTransaction]. Always close after use
/// (either committed or rolled back) to free the native object.
///
/// A transaction is a child of the database it was begun on: closing the database while a transaction is
/// still open releases it first, discarding anything uncommitted, and the transaction then throws
/// [IllegalStateException] on use. Its iterators and its [#getSnapshot() snapshot], which borrow from it, are
/// children of the transaction in turn, closed before it.
/// Close transactions before their database anyway; this only makes forgetting safe.
///
/// ```
/// try (Transaction txn = txnDb.beginTransaction(writeOptions)) {
///     txn.put("key".getBytes(), "value".getBytes());
///     txn.commit();
/// }
/// ```
public final class Transaction extends NativeObjectParent {

    /// `rocksdb_pinnableslice_t* rocksdb_transaction_get_pinned_cf(rocksdb_transaction_t* txn, const rocksdb_readoptions_t* options, rocksdb_column_family_handle_t* column_family, const char* key, size_t klen, char** errptr);`
    private static final MethodHandle MH_GET_PINNED_CF = NativeLibrary.downcall(
        "rocksdb_transaction_get_pinned_cf", FunctionDescriptor.of(ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.ADDRESS, NativeCalls.SIZE_T, ValueLayout.ADDRESS)
    );
    /// `rocksdb_pinnableslice_t* rocksdb_transaction_get_pinned_for_update_cf(rocksdb_transaction_t* txn, const rocksdb_readoptions_t* options, rocksdb_column_family_handle_t* column_family, const char* key, size_t klen, unsigned char exclusive, char** errptr);`
    private static final MethodHandle MH_GET_PINNED_FOR_UPDATE_CF = NativeLibrary.downcall(
        "rocksdb_transaction_get_pinned_for_update_cf", FunctionDescriptor.of(ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.ADDRESS, NativeCalls.SIZE_T, ValueLayout.JAVA_BYTE, ValueLayout.ADDRESS)
    );
    /// `void rocksdb_transaction_put_cf(rocksdb_transaction_t* txn, rocksdb_column_family_handle_t* column_family, const char* key, size_t klen, const char* val, size_t vlen, char** errptr);`
    private static final MethodHandle MH_PUT_CF = NativeLibrary.guardedDowncall(
        "rocksdb_transaction_put_cf", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.ADDRESS, NativeCalls.SIZE_T, ValueLayout.ADDRESS, NativeCalls.SIZE_T, ValueLayout.ADDRESS), Receiver.OWN, Transaction.class, ColumnFamilyHandle.class
    );
    /// `void rocksdb_transaction_delete_cf(rocksdb_transaction_t* txn, rocksdb_column_family_handle_t* column_family, const char* key, size_t klen, char** errptr);`
    private static final MethodHandle MH_DELETE_CF = NativeLibrary.guardedDowncall(
        "rocksdb_transaction_delete_cf", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.ADDRESS, NativeCalls.SIZE_T, ValueLayout.ADDRESS), Receiver.OWN, Transaction.class, ColumnFamilyHandle.class
    );
    /// `void rocksdb_transaction_merge_cf(rocksdb_transaction_t* txn, rocksdb_column_family_handle_t* column_family, const char* key, size_t klen, const char* val, size_t vlen, char** errptr);`
    private static final MethodHandle MH_MERGE_CF = NativeLibrary.guardedDowncall(
        "rocksdb_transaction_merge_cf", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.ADDRESS, NativeCalls.SIZE_T, ValueLayout.ADDRESS, NativeCalls.SIZE_T, ValueLayout.ADDRESS), Receiver.OWN, Transaction.class, ColumnFamilyHandle.class
    );
    /// `rocksdb_iterator_t* rocksdb_transaction_create_iterator_cf(rocksdb_transaction_t* txn, const rocksdb_readoptions_t* options, rocksdb_column_family_handle_t* column_family);`
    private static final MethodHandle MH_CREATE_ITERATOR_CF = NativeLibrary.downcall(
        "rocksdb_transaction_create_iterator_cf", FunctionDescriptor.of(ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.ADDRESS)
    );
    /// `void rocksdb_transaction_commit(rocksdb_transaction_t* txn, char** errptr);`
    private static final MethodHandle MH_COMMIT = NativeLibrary.guardedDowncall(
        "rocksdb_transaction_commit", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.ADDRESS), Receiver.OWN, Transaction.class
    );
    /// `void rocksdb_transaction_rollback(rocksdb_transaction_t* txn, char** errptr);`
    private static final MethodHandle MH_ROLLBACK = NativeLibrary.guardedDowncall(
        "rocksdb_transaction_rollback", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.ADDRESS), Receiver.OWN, Transaction.class
    );
    /// `void rocksdb_transaction_destroy(rocksdb_transaction_t* txn);`
    private static final MethodHandle MH_DESTROY = NativeLibrary.downcall(
        "rocksdb_transaction_destroy", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS)
    );
    // Note: must be freed with rocksdb_free, not rocksdb_release_snapshot
    /// `const rocksdb_snapshot_t* rocksdb_transaction_get_snapshot(rocksdb_transaction_t* txn);`
    private static final MethodHandle MH_GET_SNAPSHOT = NativeLibrary.downcall(
        "rocksdb_transaction_get_snapshot", FunctionDescriptor.of(ValueLayout.ADDRESS, ValueLayout.ADDRESS)
    );
    /// `void rocksdb_transaction_set_savepoint(rocksdb_transaction_t* txn);`
    private static final MethodHandle MH_SET_SAVEPOINT = NativeLibrary.guardedDowncall(
        "rocksdb_transaction_set_savepoint", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS), Receiver.OWN, Transaction.class
    );
    /// `void rocksdb_transaction_rollback_to_savepoint(rocksdb_transaction_t* txn, char** errptr);`
    private static final MethodHandle MH_ROLLBACK_TO_SAVEPOINT = NativeLibrary.guardedDowncall(
        "rocksdb_transaction_rollback_to_savepoint", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.ADDRESS), Receiver.OWN, Transaction.class
    );
    /// `void rocksdb_transaction_put(rocksdb_transaction_t* txn, const char* key, size_t klen, const char* val, size_t vlen, char** errptr);`
    private static final MethodHandle MH_PUT = NativeLibrary.guardedDowncall(
        "rocksdb_transaction_put", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.ADDRESS, NativeCalls.SIZE_T, ValueLayout.ADDRESS, NativeCalls.SIZE_T, ValueLayout.ADDRESS), Receiver.OWN, Transaction.class
    );
    /// `void rocksdb_transaction_delete(rocksdb_transaction_t* txn, const char* key, size_t klen, char** errptr);`
    private static final MethodHandle MH_DELETE = NativeLibrary.guardedDowncall(
        "rocksdb_transaction_delete", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.ADDRESS, NativeCalls.SIZE_T, ValueLayout.ADDRESS), Receiver.OWN, Transaction.class
    );
    /// `void rocksdb_transaction_merge(rocksdb_transaction_t* txn, const char* key, size_t klen, const char* val, size_t vlen, char** errptr);`
    private static final MethodHandle MH_MERGE = NativeLibrary.guardedDowncall(
        "rocksdb_transaction_merge", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.ADDRESS, NativeCalls.SIZE_T, ValueLayout.ADDRESS, NativeCalls.SIZE_T, ValueLayout.ADDRESS), Receiver.OWN, Transaction.class
    );
    /// `rocksdb_pinnableslice_t* rocksdb_transaction_get_pinned(rocksdb_transaction_t* txn, const rocksdb_readoptions_t* options, const char* key, size_t klen, char** errptr);`
    private static final MethodHandle MH_GET_PINNED = NativeLibrary.downcall(
        "rocksdb_transaction_get_pinned", FunctionDescriptor.of(ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.ADDRESS, NativeCalls.SIZE_T, ValueLayout.ADDRESS)
    );
    /// `rocksdb_pinnableslice_t* rocksdb_transaction_get_pinned_for_update(rocksdb_transaction_t* txn, const rocksdb_readoptions_t* options, const char* key, size_t klen, unsigned char exclusive, char** errptr);`
    private static final MethodHandle MH_GET_PINNED_FOR_UPDATE = NativeLibrary.downcall(
        "rocksdb_transaction_get_pinned_for_update", FunctionDescriptor.of(ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.ADDRESS, NativeCalls.SIZE_T, ValueLayout.JAVA_BYTE, ValueLayout.ADDRESS)
    );

    /// Whether this transaction was begun with `setSetSnapshot(true)`. RocksDB's C API
    /// returns a non-null wrapper from `rocksdb_transaction_get_snapshot` either way, but
    /// its internal `rep` is null unless this is true — dereferencing that null `rep` (e.g.
    /// via [Snapshot#sequenceNumber()] or a read through [ReadOptions#setSnapshot]) crashes
    /// the JVM instead of raising a Java exception, since the C API does not null-check.
    private final boolean hasSnapshot;

    /// The calls in flight on this transaction, so a close from another thread (its own, or its database's sweep) waits
    /// for them instead of destroying the transaction under them.
    private final ChildDomain domain;

    /// Package-private: created by TransactionDB or OptimisticTransactionDB, whose close releases this
    /// transaction (rolling back anything uncommitted) before its own native pointer, so a transaction that
    /// outlives its database throws [IllegalStateException] instead of touching freed memory.
    ///
    /// @param owningDb    the database this transaction was begun on
    /// @param ptr         the native `rocksdb_transaction_t*`
    /// @param hasSnapshot whether this transaction was begun with `setSetSnapshot(true)`
    Transaction(NativeObjectParent owningDb, MemorySegment ptr, boolean hasSnapshot) {
        super(ptr);
        this.hasSnapshot = hasSnapshot;
        this.domain = new ChildDomain();
        // The database this transaction was begun on, which releases it if it is still open when it closes.
        childOf(owningDb);
    }

    /// @return the domain the calls on this transaction count in
    ChildDomain domain() {
        return domain;
    }

    @Override
    Domain callDomain() {
        return domain;
    }

    @Override
    void awaitCalls() {
        domain.synchronize();
    }

    // -----------------------------------------------------------------------
    // Write operations
    // -----------------------------------------------------------------------

    /// Stages a put inside this transaction. Slow path: allocates native memory for key/value.
    ///
    /// @param key   key bytes
    /// @param value value bytes
    public void put(byte[] key, byte[] value) {
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment err = NativeCalls.errHolder(arena);
            MemorySegment k = NativeCalls.toNative(arena, key);
            MemorySegment v = NativeCalls.toNative(arena, value);
            MH_PUT.invokeExact(this, k, (long) key.length, v, (long) value.length, err);
            NativeCalls.checkError(err);
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("transaction put failed", t);
        }
    }

    /// Stages a put inside this transaction. Zero-copy for direct [ByteBuffer]s.
    ///
    /// @param key   direct [ByteBuffer] containing the key
    /// @param value direct [ByteBuffer] containing the value
    public void put(ByteBuffer key, ByteBuffer value) {
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment err = NativeCalls.errHolder(arena);
            MH_PUT.invokeExact(this,
                    MemorySegment.ofBuffer(key), (long) key.remaining(),
                    MemorySegment.ofBuffer(value), (long) value.remaining(), err);
            NativeCalls.checkError(err);
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("transaction put failed", t);
        }
    }

    /// Stages a put inside this transaction. Zero-copy for [MemorySegment]s.
    ///
    /// @param key   native segment containing the key
    /// @param value native segment containing the value
    public void put(MemorySegment key, MemorySegment value) {
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment err = NativeCalls.errHolder(arena);
            MH_PUT.invokeExact(this, key, key.byteSize(), value, value.byteSize(), err);
            NativeCalls.checkError(err);
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("transaction put failed", t);
        }
    }

    /// Stages a delete inside this transaction. Slow path: allocates native memory for key.
    ///
    /// @param key key bytes to delete
    public void delete(byte[] key) {
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment err = NativeCalls.errHolder(arena);
            MemorySegment k = NativeCalls.toNative(arena, key);
            MH_DELETE.invokeExact(this, k, (long) key.length, err);
            NativeCalls.checkError(err);
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("transaction delete failed", t);
        }
    }

    /// Stages a delete inside this transaction. Zero-copy for direct [ByteBuffer]s.
    ///
    /// @param key direct [ByteBuffer] containing the key to delete
    public void delete(ByteBuffer key) {
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment err = NativeCalls.errHolder(arena);
            MH_DELETE.invokeExact(this, MemorySegment.ofBuffer(key), (long) key.remaining(), err);
            NativeCalls.checkError(err);
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("transaction delete failed", t);
        }
    }

    /// Stages a delete inside this transaction. Zero-copy for [MemorySegment]s.
    ///
    /// @param key native segment containing the key to delete
    public void delete(MemorySegment key) {
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment err = NativeCalls.errHolder(arena);
            MH_DELETE.invokeExact(this, key, key.byteSize(), err);
            NativeCalls.checkError(err);
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("transaction delete failed", t);
        }
    }

    /// Stages a merge inside this transaction. Slow path: allocates native memory for key/value.
    ///
    /// @param key   the key to merge into
    /// @param value the merge operand
    public void merge(byte[] key, byte[] value) {
        try (Arena arena = Arena.ofConfined()) {
            merge(arena, NativeCalls.toNative(arena, key), NativeCalls.toNative(arena, value));
        }
    }

    /// Stages a merge inside this transaction. Zero-copy for direct [ByteBuffer]s.
    ///
    /// @param key   direct [ByteBuffer] containing the key
    /// @param value direct [ByteBuffer] containing the merge operand
    public void merge(ByteBuffer key, ByteBuffer value) {
        try (Arena arena = Arena.ofConfined()) {
            merge(arena, MemorySegment.ofBuffer(key), MemorySegment.ofBuffer(value));
        }
    }

    /// Stages a merge inside this transaction. Zero-copy for [MemorySegment]s.
    ///
    /// @param key   native segment containing the key
    /// @param value native segment containing the merge operand
    public void merge(MemorySegment key, MemorySegment value) {
        try (Arena arena = Arena.ofConfined()) {
            merge(arena, key, value);
        }
    }

    /// Merge core using the caller's arena — every tier above builds its segments then delegates here.
    private void merge(Arena arena, MemorySegment key, MemorySegment value) {
        try {
            MemorySegment err = NativeCalls.errHolder(arena);
            MH_MERGE.invokeExact(this, key, key.byteSize(), value, value.byteSize(), err);
            NativeCalls.checkError(err);
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("transaction merge failed", t);
        }
    }

    // -----------------------------------------------------------------------
    // Read operations
    // -----------------------------------------------------------------------

    /// Reads the value for `key` within this transaction, using PinnableSlice
    /// to avoid an intermediate copy. Returns `null` if not found.
    ///
    /// Slow path: allocates native memory for the key.
    ///
    /// @param readOptions read options for this read
    /// @param key         key bytes to look up
    /// @return value bytes, or `null` if the key does not exist
    public byte[] get(ReadOptions readOptions, byte[] key) {
        // Explicit section, not a guarded handle: it spans the pinned value, which points into the database, until it is consumed.
        int token = domain.enter();
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment err = NativeCalls.errHolder(arena);
            MemorySegment k = NativeCalls.toNative(arena, key);

            MemorySegment pin = (MemorySegment) MH_GET_PINNED.invokeExact(
                    ptr(), readOptions.readPtr(), k, (long) key.length, err);

            NativeCalls.checkError(err);

            if (MemorySegment.NULL.equals(pin)) {
                return null;
            }
            try (PinnableSlice slice = PinnableSlice.wrap(pin)) {
                return slice.toByteArray(err);
            }
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("transaction get failed", t);
        } finally {
            domain.exit(token);
        }
    }

    /// Single-copy get within this transaction into a direct [ByteBuffer], via PinnableSlice.
    /// Copies nothing into `value` when its remaining capacity is too small.
    ///
    /// @param readOptions read options for this read
    /// @param key         direct [ByteBuffer] containing the key
    /// @param value       direct [ByteBuffer] to write the value into
    /// @return [CopyResult.Copied] if copied, [CopyResult.NotEnoughCapacity] if `value` is too
    /// small, or [CopyResult.NotFound] if the key is absent
    @CheckReturnValue
    public CopyResult get(ReadOptions readOptions, ByteBuffer key, ByteBuffer value) {
        // Explicit section, not a guarded handle: it spans the pinned value, which points into the database, until it is consumed.
        int token = domain.enter();
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment err = NativeCalls.errHolder(arena);
            MemorySegment pin = (MemorySegment) MH_GET_PINNED.invokeExact(
                    ptr(), readOptions.readPtr(), MemorySegment.ofBuffer(key), (long) key.remaining(), err);
            NativeCalls.checkError(err);
            if (MemorySegment.NULL.equals(pin)) {
                return CopyResult.NotFound.INSTANCE;
            }
            try (PinnableSlice slice = PinnableSlice.wrap(pin)) {
                return slice.copyInto(value, err);
            }
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("transaction get failed", t);
        } finally {
            domain.exit(token);
        }
    }

    /// Single-copy get within this transaction into a caller-supplied native segment, via
    /// PinnableSlice. Copies nothing into `value` when its capacity is too small.
    ///
    /// @param readOptions read options for this read
    /// @param key         native segment containing the key
    /// @param value       native segment to write the value into
    /// @return [CopyResult.Copied] if copied, [CopyResult.NotEnoughCapacity] if `value` is too
    /// small, or [CopyResult.NotFound] if the key is absent
    @CheckReturnValue
    public CopyResult get(ReadOptions readOptions, MemorySegment key, MemorySegment value) {
        // Explicit section, not a guarded handle: it spans the pinned value, which points into the database, until it is consumed.
        int token = domain.enter();
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment err = NativeCalls.errHolder(arena);
            MemorySegment pin = (MemorySegment) MH_GET_PINNED.invokeExact(
                    ptr(), readOptions.readPtr(), key, key.byteSize(), err);
            NativeCalls.checkError(err);
            if (MemorySegment.NULL.equals(pin)) {
                return CopyResult.NotFound.INSTANCE;
            }
            try (PinnableSlice slice = PinnableSlice.wrap(pin)) {
                return slice.copyInto(value, value.byteSize(), err);
            }
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("transaction get failed", t);
        } finally {
            domain.exit(token);
        }
    }

    /// Scoped zero-copy get: reads `key` via `rocksdb_transaction_get_pinned` and passes
    /// a read-only view of the value directly to `fn`, with no intermediate copy.
    ///
    /// The view passed to `fn` is bound to an arena that is closed the moment `fn`
    /// returns, so it must not be retained beyond the call — doing so throws
    /// `IllegalStateException` (used after this call returns) or `WrongThreadException`
    /// (used from another thread) rather than reading freed memory.
    ///
    /// @param <R>         the type produced by `fn`
    /// @param readOptions read options for this read
    /// @param key         native segment containing the key
    /// @param fn          callback invoked with a zero-copy view of the pinned value
    /// @throws NullPointerException if `fn` returns `null`
    /// @return the result of `fn`, or `null` if `key` is absent
    public <R> R get(ReadOptions readOptions, MemorySegment key, Mapper<R> fn) {
        // Explicit section, not a guarded handle: it spans the pinned value, which points into the database, until it is consumed.
        int token = domain.enter();
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment err = NativeCalls.errHolder(arena);
            MemorySegment pin;
            try {
                pin = (MemorySegment) MH_GET_PINNED.invokeExact(ptr(), readOptions.readPtr(), key, key.byteSize(), err);
            } catch (Throwable t) {
                throw NativeCalls.wrapInvokeFailure("get_pinned failed", t);
            }
            NativeCalls.checkError(err);
            if (MemorySegment.NULL.equals(pin)) {
                return null;
            }
            try (PinnableSlice slice = PinnableSlice.wrap(pin)) {
                return slice.map(arena, fn, err);
            }
        } finally {
            domain.exit(token);
        }
    }

    /// Reads the value for `key` and acquires a pessimistic lock on it for
    /// the duration of this transaction, via PinnableSlice. Returns `null` if not found.
    ///
    /// @param readOptions read options for this read
    /// @param key         key bytes to look up
    /// @param exclusive   if `true`, acquires an exclusive (write) lock; otherwise a shared (read) lock
    /// @return value bytes, or `null` if the key does not exist
    public byte[] getForUpdate(ReadOptions readOptions, byte[] key, boolean exclusive) {
        // Explicit section, not a guarded handle: it spans the pinned value, which points into the database, until it is consumed.
        int token = domain.enter();
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment err = NativeCalls.errHolder(arena);
            MemorySegment pin = (MemorySegment) MH_GET_PINNED_FOR_UPDATE.invokeExact(
                    ptr(), readOptions.readPtr(), NativeCalls.toNative(arena, key), (long) key.length,
                    NativeCalls.toByte(exclusive), err);
            NativeCalls.checkError(err);
            if (MemorySegment.NULL.equals(pin)) {
                return null;
            }
            try (PinnableSlice slice = PinnableSlice.wrap(pin)) {
                return slice.toByteArray(err);
            }
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("transaction getForUpdate failed", t);
        } finally {
            domain.exit(token);
        }
    }

    /// Reads `key` into a direct [ByteBuffer] and acquires a pessimistic lock on it for the
    /// duration of this transaction, via PinnableSlice. Copies nothing into `value` when its
    /// remaining capacity is too small.
    ///
    /// @param readOptions read options for this read
    /// @param key         direct [ByteBuffer] containing the key
    /// @param value       direct [ByteBuffer] to write the value into
    /// @param exclusive   if `true`, acquires an exclusive (write) lock; otherwise a shared (read) lock
    /// @return [CopyResult.Copied] if copied, [CopyResult.NotEnoughCapacity] if `value` is too
    /// small, or [CopyResult.NotFound] if the key is absent
    @CheckReturnValue
    public CopyResult getForUpdate(ReadOptions readOptions, ByteBuffer key, ByteBuffer value, boolean exclusive) {
        // Explicit section, not a guarded handle: it spans the pinned value, which points into the database, until it is consumed.
        int token = domain.enter();
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment err = NativeCalls.errHolder(arena);
            MemorySegment pin = (MemorySegment) MH_GET_PINNED_FOR_UPDATE.invokeExact(
                    ptr(), readOptions.readPtr(), MemorySegment.ofBuffer(key), (long) key.remaining(),
                    NativeCalls.toByte(exclusive), err);
            NativeCalls.checkError(err);
            if (MemorySegment.NULL.equals(pin)) {
                return CopyResult.NotFound.INSTANCE;
            }
            try (PinnableSlice slice = PinnableSlice.wrap(pin)) {
                return slice.copyInto(value, err);
            }
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("transaction getForUpdate failed", t);
        } finally {
            domain.exit(token);
        }
    }

    /// Reads `key` into a caller-supplied native segment and acquires a pessimistic lock on it
    /// for the duration of this transaction, via PinnableSlice. Copies nothing into `value`
    /// when its capacity is too small.
    ///
    /// @param readOptions read options for this read
    /// @param key         native segment containing the key
    /// @param value       native segment to write the value into
    /// @param exclusive   if `true`, acquires an exclusive (write) lock; otherwise a shared (read) lock
    /// @return [CopyResult.Copied] if copied, [CopyResult.NotEnoughCapacity] if `value` is too
    /// small, or [CopyResult.NotFound] if the key is absent
    @CheckReturnValue
    public CopyResult getForUpdate(ReadOptions readOptions, MemorySegment key, MemorySegment value, boolean exclusive) {
        // Explicit section, not a guarded handle: it spans the pinned value, which points into the database, until it is consumed.
        int token = domain.enter();
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment err = NativeCalls.errHolder(arena);
            MemorySegment pin = (MemorySegment) MH_GET_PINNED_FOR_UPDATE.invokeExact(
                    ptr(), readOptions.readPtr(), key, key.byteSize(),
                    NativeCalls.toByte(exclusive), err);
            NativeCalls.checkError(err);
            if (MemorySegment.NULL.equals(pin)) {
                return CopyResult.NotFound.INSTANCE;
            }
            try (PinnableSlice slice = PinnableSlice.wrap(pin)) {
                return slice.copyInto(value, value.byteSize(), err);
            }
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("transaction getForUpdate failed", t);
        } finally {
            domain.exit(token);
        }
    }

    // -----------------------------------------------------------------------
    // Write operations — column family overloads
    // -----------------------------------------------------------------------

    /// Stages a put into `cf` inside this transaction. Slow path: allocates native memory.
    ///
    /// @param cf    target column family
    /// @param key   key bytes
    /// @param value value bytes
    public void put(ColumnFamilyHandle cf, byte[] key, byte[] value) {
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment err = NativeCalls.errHolder(arena);
            MH_PUT_CF.invokeExact(this, cf,
                    NativeCalls.toNative(arena, key), (long) key.length,
                    NativeCalls.toNative(arena, value), (long) value.length, err);
            NativeCalls.checkError(err);
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("transaction put failed", t);
        }
    }

    /// Stages a put into `cf` inside this transaction. Zero-copy for direct [ByteBuffer]s.
    ///
    /// @param cf    target column family
    /// @param key   direct [ByteBuffer] containing the key
    /// @param value direct [ByteBuffer] containing the value
    public void put(ColumnFamilyHandle cf, ByteBuffer key, ByteBuffer value) {
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment err = NativeCalls.errHolder(arena);
            MH_PUT_CF.invokeExact(this, cf,
                    MemorySegment.ofBuffer(key), (long) key.remaining(),
                    MemorySegment.ofBuffer(value), (long) value.remaining(), err);
            NativeCalls.checkError(err);
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("transaction put failed", t);
        }
    }

    /// Stages a put into `cf` inside this transaction. Zero-copy for [MemorySegment]s.
    ///
    /// @param cf    target column family
    /// @param key   native segment containing the key
    /// @param value native segment containing the value
    public void put(ColumnFamilyHandle cf, MemorySegment key, MemorySegment value) {
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment err = NativeCalls.errHolder(arena);
            MH_PUT_CF.invokeExact(this, cf, key, key.byteSize(), value, value.byteSize(), err);
            NativeCalls.checkError(err);
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("transaction put failed", t);
        }
    }

    /// Stages a delete of `key` from `cf` inside this transaction. Slow path.
    ///
    /// @param cf  target column family
    /// @param key key bytes to delete
    public void delete(ColumnFamilyHandle cf, byte[] key) {
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment err = NativeCalls.errHolder(arena);
            MH_DELETE_CF.invokeExact(this, cf,
                    NativeCalls.toNative(arena, key), (long) key.length, err);
            NativeCalls.checkError(err);
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("transaction delete failed", t);
        }
    }

    /// Stages a delete of `key` from `cf` inside this transaction. Zero-copy for direct
    /// [ByteBuffer]s.
    ///
    /// @param cf  target column family
    /// @param key direct [ByteBuffer] containing the key to delete
    public void delete(ColumnFamilyHandle cf, ByteBuffer key) {
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment err = NativeCalls.errHolder(arena);
            MH_DELETE_CF.invokeExact(this, cf, MemorySegment.ofBuffer(key), (long) key.remaining(), err);
            NativeCalls.checkError(err);
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("transaction delete failed", t);
        }
    }

    /// Stages a delete of `key` from `cf` inside this transaction. Zero-copy for [MemorySegment]s.
    ///
    /// @param cf  target column family
    /// @param key native segment containing the key to delete
    public void delete(ColumnFamilyHandle cf, MemorySegment key) {
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment err = NativeCalls.errHolder(arena);
            MH_DELETE_CF.invokeExact(this, cf, key, key.byteSize(), err);
            NativeCalls.checkError(err);
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("transaction delete failed", t);
        }
    }

    /// Stages a merge into `cf` inside this transaction. Slow path: allocates native memory.
    ///
    /// @param cf    target column family
    /// @param key   the key to merge into
    /// @param value the merge operand
    public void merge(ColumnFamilyHandle cf, byte[] key, byte[] value) {
        try (Arena arena = Arena.ofConfined()) {
            merge(arena, cf, NativeCalls.toNative(arena, key), NativeCalls.toNative(arena, value));
        }
    }

    /// Stages a merge into `cf` inside this transaction. Zero-copy for direct [ByteBuffer]s.
    ///
    /// @param cf    target column family
    /// @param key   direct [ByteBuffer] containing the key
    /// @param value direct [ByteBuffer] containing the merge operand
    public void merge(ColumnFamilyHandle cf, ByteBuffer key, ByteBuffer value) {
        try (Arena arena = Arena.ofConfined()) {
            merge(arena, cf, MemorySegment.ofBuffer(key), MemorySegment.ofBuffer(value));
        }
    }

    /// Stages a merge into `cf` inside this transaction. Zero-copy for [MemorySegment]s.
    ///
    /// @param cf    target column family
    /// @param key   native segment containing the key
    /// @param value native segment containing the merge operand
    public void merge(ColumnFamilyHandle cf, MemorySegment key, MemorySegment value) {
        try (Arena arena = Arena.ofConfined()) {
            merge(arena, cf, key, value);
        }
    }

    /// Merge-into-cf core using the caller's arena — every tier above delegates here.
    private void merge(Arena arena, ColumnFamilyHandle cf, MemorySegment key, MemorySegment value) {
        try {
            MemorySegment err = NativeCalls.errHolder(arena);
            MH_MERGE_CF.invokeExact(this, cf, key, key.byteSize(), value, value.byteSize(), err);
            NativeCalls.checkError(err);
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("transaction merge failed", t);
        }
    }

    // -----------------------------------------------------------------------
    // Read operations — column family overloads
    // -----------------------------------------------------------------------

    /// Reads `key` from `cf` within this transaction via PinnableSlice. Returns `null` if not found.
    ///
    /// @param cf          column family to read from
    /// @param readOptions read options for this read
    /// @param key         key bytes to look up
    /// @return value bytes, or `null` if the key does not exist
    public byte[] get(ColumnFamilyHandle cf, ReadOptions readOptions, byte[] key) {
        // Explicit section, not a guarded handle: it spans the pinned value, which points into the database, until it is consumed.
        int token = domain.enter();
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment err = NativeCalls.errHolder(arena);
            MemorySegment pin = (MemorySegment) MH_GET_PINNED_CF.invokeExact(
                    ptr(), readOptions.readPtr(), cf.ptr(),
                    NativeCalls.toNative(arena, key), (long) key.length, err);
            NativeCalls.checkError(err);
            if (MemorySegment.NULL.equals(pin)) {
                return null;
            }
            try (PinnableSlice slice = PinnableSlice.wrap(pin)) {
                return slice.toByteArray(err);
            }
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("transaction get failed", t);
        } finally {
            domain.exit(token);
        }
    }

    /// Single-copy get from `cf` within this transaction into a direct [ByteBuffer], via
    /// PinnableSlice. Copies nothing into `value` when its remaining capacity is too small.
    ///
    /// @param cf          column family to read from
    /// @param readOptions read options for this read
    /// @param key         direct [ByteBuffer] containing the key
    /// @param value       direct [ByteBuffer] to write the value into
    /// @return [CopyResult.Copied] if copied, [CopyResult.NotEnoughCapacity] if `value` is too
    /// small, or [CopyResult.NotFound] if the key is absent
    @CheckReturnValue
    public CopyResult get(ColumnFamilyHandle cf, ReadOptions readOptions, ByteBuffer key, ByteBuffer value) {
        // Explicit section, not a guarded handle: it spans the pinned value, which points into the database, until it is consumed.
        int token = domain.enter();
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment err = NativeCalls.errHolder(arena);
            MemorySegment pin = (MemorySegment) MH_GET_PINNED_CF.invokeExact(
                    ptr(), readOptions.readPtr(), cf.ptr(),
                    MemorySegment.ofBuffer(key), (long) key.remaining(), err);
            NativeCalls.checkError(err);
            if (MemorySegment.NULL.equals(pin)) {
                return CopyResult.NotFound.INSTANCE;
            }
            try (PinnableSlice slice = PinnableSlice.wrap(pin)) {
                return slice.copyInto(value, err);
            }
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("transaction get failed", t);
        } finally {
            domain.exit(token);
        }
    }

    /// Single-copy get from `cf` within this transaction into a caller-supplied native segment,
    /// via PinnableSlice. Copies nothing into `value` when its capacity is too small.
    ///
    /// @param cf          column family to read from
    /// @param readOptions read options for this read
    /// @param key         native segment containing the key
    /// @param value       native segment to write the value into
    /// @return [CopyResult.Copied] if copied, [CopyResult.NotEnoughCapacity] if `value` is too
    /// small, or [CopyResult.NotFound] if the key is absent
    @CheckReturnValue
    public CopyResult get(ColumnFamilyHandle cf, ReadOptions readOptions, MemorySegment key, MemorySegment value) {
        // Explicit section, not a guarded handle: it spans the pinned value, which points into the database, until it is consumed.
        int token = domain.enter();
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment err = NativeCalls.errHolder(arena);
            MemorySegment pin = (MemorySegment) MH_GET_PINNED_CF.invokeExact(
                    ptr(), readOptions.readPtr(), cf.ptr(), key, key.byteSize(), err);
            NativeCalls.checkError(err);
            if (MemorySegment.NULL.equals(pin)) {
                return CopyResult.NotFound.INSTANCE;
            }
            try (PinnableSlice slice = PinnableSlice.wrap(pin)) {
                return slice.copyInto(value, value.byteSize(), err);
            }
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("transaction get failed", t);
        } finally {
            domain.exit(token);
        }
    }

    /// Scoped zero-copy get from `cf`. See
    /// [#get(ReadOptions, MemorySegment, Mapper)] for the lifetime contract on
    /// the view passed to `fn`.
    ///
    /// @param <R>         the type produced by `fn`
    /// @param cf          column family to read from
    /// @param readOptions read options for this read
    /// @param key         native segment containing the key
    /// @param fn          callback invoked with a zero-copy view of the pinned value
    /// @throws NullPointerException if `fn` returns `null`
    /// @return the result of `fn`, or `null` if `key` is absent
    public <R> R get(ColumnFamilyHandle cf, ReadOptions readOptions, MemorySegment key,
                      Mapper<R> fn) {
        // Explicit section, not a guarded handle: it spans the pinned value, which points into the database, until it is consumed.
        int token = domain.enter();
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment err = NativeCalls.errHolder(arena);
            MemorySegment pin;
            try {
                pin = (MemorySegment) MH_GET_PINNED_CF.invokeExact(
                        ptr(), readOptions.readPtr(), cf.ptr(), key, key.byteSize(), err);
            } catch (Throwable t) {
                throw NativeCalls.wrapInvokeFailure("get_pinned failed", t);
            }
            NativeCalls.checkError(err);
            if (MemorySegment.NULL.equals(pin)) {
                return null;
            }
            try (PinnableSlice slice = PinnableSlice.wrap(pin)) {
                return slice.map(arena, fn, err);
            }
        } finally {
            domain.exit(token);
        }
    }

    /// Reads `key` from `cf` and acquires a lock for the duration of this transaction, via
    /// PinnableSlice. Returns `null` if not found.
    ///
    /// @param cf          column family to read from
    /// @param readOptions read options for this read
    /// @param key         key bytes to look up
    /// @param exclusive   if `true`, acquires an exclusive (write) lock; otherwise a shared (read) lock
    /// @return value bytes, or `null` if the key does not exist
    public byte[] getForUpdate(ColumnFamilyHandle cf, ReadOptions readOptions, byte[] key, boolean exclusive) {
        // Explicit section, not a guarded handle: it spans the pinned value, which points into the database, until it is consumed.
        int token = domain.enter();
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment err = NativeCalls.errHolder(arena);
            MemorySegment pin = (MemorySegment) MH_GET_PINNED_FOR_UPDATE_CF.invokeExact(
                    ptr(), readOptions.readPtr(), cf.ptr(), NativeCalls.toNative(arena, key), (long) key.length,
                    NativeCalls.toByte(exclusive), err);
            NativeCalls.checkError(err);
            if (MemorySegment.NULL.equals(pin)) {
                return null;
            }
            try (PinnableSlice slice = PinnableSlice.wrap(pin)) {
                return slice.toByteArray(err);
            }
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("transaction getForUpdate failed", t);
        } finally {
            domain.exit(token);
        }
    }

    /// Reads `key` from `cf` into a direct [ByteBuffer] and acquires a pessimistic lock on it
    /// for the duration of this transaction, via PinnableSlice. Copies nothing into `value`
    /// when its remaining capacity is too small.
    ///
    /// @param cf          column family to read from
    /// @param readOptions read options for this read
    /// @param key         direct [ByteBuffer] containing the key
    /// @param value       direct [ByteBuffer] to write the value into
    /// @param exclusive   if `true`, acquires an exclusive (write) lock; otherwise a shared (read) lock
    /// @return [CopyResult.Copied] if copied, [CopyResult.NotEnoughCapacity] if `value` is too
    /// small, or [CopyResult.NotFound] if the key is absent
    @CheckReturnValue
    public CopyResult getForUpdate(ColumnFamilyHandle cf, ReadOptions readOptions,
                                    ByteBuffer key, ByteBuffer value, boolean exclusive) {
        // Explicit section, not a guarded handle: it spans the pinned value, which points into the database, until it is consumed.
        int token = domain.enter();
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment err = NativeCalls.errHolder(arena);
            MemorySegment pin = (MemorySegment) MH_GET_PINNED_FOR_UPDATE_CF.invokeExact(
                    ptr(), readOptions.readPtr(), cf.ptr(),
                    MemorySegment.ofBuffer(key), (long) key.remaining(),
                    NativeCalls.toByte(exclusive), err);
            NativeCalls.checkError(err);
            if (MemorySegment.NULL.equals(pin)) {
                return CopyResult.NotFound.INSTANCE;
            }
            try (PinnableSlice slice = PinnableSlice.wrap(pin)) {
                return slice.copyInto(value, err);
            }
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("transaction getForUpdate failed", t);
        } finally {
            domain.exit(token);
        }
    }

    /// Reads `key` from `cf` into a caller-supplied native segment and acquires a pessimistic
    /// lock on it for the duration of this transaction, via PinnableSlice. Copies nothing into
    /// `value` when its capacity is too small.
    ///
    /// @param cf          column family to read from
    /// @param readOptions read options for this read
    /// @param key         native segment containing the key
    /// @param value       native segment to write the value into
    /// @param exclusive   if `true`, acquires an exclusive (write) lock; otherwise a shared (read) lock
    /// @return [CopyResult.Copied] if copied, [CopyResult.NotEnoughCapacity] if `value` is too
    /// small, or [CopyResult.NotFound] if the key is absent
    @CheckReturnValue
    public CopyResult getForUpdate(ColumnFamilyHandle cf, ReadOptions readOptions,
                                    MemorySegment key, MemorySegment value, boolean exclusive) {
        // Explicit section, not a guarded handle: it spans the pinned value, which points into the database, until it is consumed.
        int token = domain.enter();
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment err = NativeCalls.errHolder(arena);
            MemorySegment pin = (MemorySegment) MH_GET_PINNED_FOR_UPDATE_CF.invokeExact(
                    ptr(), readOptions.readPtr(), cf.ptr(), key, key.byteSize(),
                    NativeCalls.toByte(exclusive), err);
            NativeCalls.checkError(err);
            if (MemorySegment.NULL.equals(pin)) {
                return CopyResult.NotFound.INSTANCE;
            }
            try (PinnableSlice slice = PinnableSlice.wrap(pin)) {
                return slice.copyInto(value, value.byteSize(), err);
            }
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("transaction getForUpdate failed", t);
        } finally {
            domain.exit(token);
        }
    }

    /// Returns a new iterator scoped to `cf` within this transaction.
    ///
    /// @param cf          column family to iterate over
    /// @param readOptions read options for this iterator
    /// @return a new [RocksIterator]; caller must close it
    public RocksIterator newIterator(ColumnFamilyHandle cf, ReadOptions readOptions) {
        // Explicit section, not a guarded handle: it spans the child's registration, so a close cannot sweep the children between the
        // downcall and the registration and leak it.
        int token = domain.enter();
        try {
            MemorySegment iterPtr = (MemorySegment) MH_CREATE_ITERATOR_CF.invokeExact(
                    ptr(), readOptions.readPtr(), cf.ptr());
            // A child of this transaction, so it is released before the transaction is destroyed.
            return RocksIterator.create(this, readOptions, iterPtr);
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("newIterator failed", t);
        } finally {
            domain.exit(token);
        }
    }

    // -----------------------------------------------------------------------
    // Snapshot
    // -----------------------------------------------------------------------

    /// Returns the snapshot associated with this transaction. The returned [Snapshot] must
    /// always be closed after use (freed via `rocksdb_free`).
    ///
    /// @return the transaction's snapshot
    /// @throws IllegalStateException if this transaction was not begun with
    ///                                `setSetSnapshot(true)` on its [TransactionOptions]
    ///                                (or [OptimisticTransactionOptions]) — RocksDB's C API
    ///                                would otherwise hand back a snapshot wrapper whose use
    ///                                crashes the JVM instead of raising a Java exception
    public Snapshot getSnapshot() {
        if (!hasSnapshot) {
            throw new IllegalStateException("no snapshot: begin this transaction with "
                    + "TransactionOptions.setSetSnapshot(true) (or the OptimisticTransactionOptions "
                    + "equivalent) before calling getSnapshot()");
        }
        // Explicit section, not a guarded handle: it spans the child's registration, so a close cannot sweep the children between the
        // downcall and the registration and leak it.
        int token = domain.enter();
        try {
            MemorySegment snapPtr = (MemorySegment) MH_GET_SNAPSHOT.invokeExact(ptr());
            return new Snapshot(this, snapPtr); // a child of this transaction; released via rocksdb_free
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("getSnapshot failed", t);
        } finally {
            domain.exit(token);
        }
    }

    // -----------------------------------------------------------------------
    // Transaction control
    // -----------------------------------------------------------------------

    /// Commits all staged operations in this transaction. Iterators and the [#getSnapshot() snapshot] obtained
    /// from this transaction are closed, whether or not the commit succeeds: RocksDB invalidates the iterators and
    /// frees the snapshot.
    ///
    /// @throws IllegalStateException if called from inside a [Mapper] of one of this transaction's iterators
    public void commit() {
        refuseFromInsideAMapper();
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment err = NativeCalls.errHolder(arena);
            MH_COMMIT.invokeExact(this, err);
            NativeCalls.checkError(err);
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("transaction commit failed", t);
        } finally {
            // Also on failure: RocksDB clears the transaction before reporting most errors, which invalidates the
            // iterators and frees the snapshot, so they must not stay usable here.
            releaseChildren();
        }
    }

    /// Rolls back all staged operations in this transaction. Iterators and the [#getSnapshot() snapshot] obtained
    /// from this transaction are closed, whether or not the rollback succeeds: RocksDB invalidates the iterators and
    /// frees the snapshot.
    ///
    /// @throws IllegalStateException if called from inside a [Mapper] of one of this transaction's iterators
    public void rollback() {
        refuseFromInsideAMapper();
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment err = NativeCalls.errHolder(arena);
            MH_ROLLBACK.invokeExact(this, err);
            NativeCalls.checkError(err);
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("transaction rollback failed", t);
        } finally {
            // Also on failure: RocksDB clears the transaction before reporting most errors, which invalidates the
            // iterators and frees the snapshot, so they must not stay usable here.
            releaseChildren();
        }
    }

    /// Records a savepoint. Rollback can return to this point via [#rollbackToSavePoint()].
    public void setSavePoint() {
        try {
            MH_SET_SAVEPOINT.invokeExact(this);
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("transaction setSavePoint failed", t);
        }
    }

    /// Rolls back to the most recent savepoint set by [#setSavePoint()]. Iterators obtained from this transaction
    /// are closed: RocksDB invalidates them on rollback.
    ///
    /// @throws IllegalStateException if called from inside a [Mapper] of one of this transaction's iterators
    public void rollbackToSavePoint() {
        refuseFromInsideAMapper();
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment err = NativeCalls.errHolder(arena);
            MH_ROLLBACK_TO_SAVEPOINT.invokeExact(this, err);
            NativeCalls.checkError(err);
            // Only after success, unlike commit/rollback: the one error here is NotFound (no savepoint), which
            // leaves the write batch and so its iterators untouched, and they stay valid.
            releaseChildren(RocksIterator.class);
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("transaction rollbackToSavePoint failed", t);
        }
    }

    /// Destroys the native transaction object. Does _not_ commit or rollback;
    /// call [#commit()] or [#rollback()] first: anything uncommitted is discarded. Its iterators are
    /// closed first, and a transaction closed on its own stops being tracked by its database.
    @Override
    protected void tryClose(MemorySegment ptr) throws Throwable {
        releaseChildren();
        MH_DESTROY.invokeExact(ptr);
    }

}
