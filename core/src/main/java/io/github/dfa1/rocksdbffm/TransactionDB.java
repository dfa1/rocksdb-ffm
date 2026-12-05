package io.github.dfa1.rocksdbffm;

import javax.annotation.CheckReturnValue;
import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.lang.invoke.MethodHandle;
import java.nio.ByteBuffer;
import java.util.Optional;
import java.util.OptionalLong;

/// FFM wrapper for `rocksdb_transactiondb_t` — a RocksDB database with pessimistic
/// (locking) transaction support.
/// ```
/// try (TransactionDBOptions txnDbOpts = TransactionDBOptions.newTransactionDBOptions();
///      Options opts = Options.newOptions().setCreateIfMissing(true);
///      TransactionDB db = TransactionDB.open(opts, txnDbOpts, path)) {
///     try (WriteOptions wo = WriteOptions.newWriteOptions();
///          Transaction txn = db.beginTransaction(wo)) {
///         txn.put("key".getBytes(), "value".getBytes());
///         txn.commit();
///     }
/// }
/// ```
public final class TransactionDB extends NativeDBWithBaseDB
        implements RocksDBCompactionOperations, RocksDBMonitoringOperations, RocksDBTracingOperations {

    // -----------------------------------------------------------------------
    // Method handles
    // -----------------------------------------------------------------------

    /// `void rocksdb_transactiondb_close(rocksdb_transactiondb_t* txn_db);`
    private static final MethodHandle MH_CLOSE = NativeLibrary.downcall(
        "rocksdb_transactiondb_close", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS)
    );
    /// `void rocksdb_transactiondb_close_base_db(rocksdb_t* base_db);`
    private static final MethodHandle MH_CLOSE_BASE_DB = NativeLibrary.downcall(
        "rocksdb_transactiondb_close_base_db", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS)
    );
    /// `rocksdb_transaction_t* rocksdb_transaction_begin(rocksdb_transactiondb_t* txn_db, const rocksdb_writeoptions_t* write_options, const rocksdb_transaction_options_t* txn_options, rocksdb_transaction_t* old_txn);`
    private static final MethodHandle MH_BEGIN = NativeLibrary.downcall(
        "rocksdb_transaction_begin", FunctionDescriptor.of(ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.ADDRESS)
    );
    /// `const rocksdb_snapshot_t* rocksdb_transactiondb_create_snapshot(rocksdb_transactiondb_t* txn_db);`
    private static final MethodHandle MH_CREATE_SNAPSHOT = NativeLibrary.downcall(
        "rocksdb_transactiondb_create_snapshot", FunctionDescriptor.of(ValueLayout.ADDRESS, ValueLayout.ADDRESS)
    );
    /// `void rocksdb_transactiondb_flush(rocksdb_transactiondb_t* txn_db, const rocksdb_flushoptions_t* options, char** errptr);`
    private static final MethodHandle MH_FLUSH = NativeLibrary.guardedDowncall(
        "rocksdb_transactiondb_flush", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.ADDRESS), Receiver.OWN, TransactionDB.class, FlushOptions.class
    );
    /// `void rocksdb_transactiondb_flush_wal(rocksdb_transactiondb_t* txn_db, unsigned char sync, char** errptr);`
    private static final MethodHandle MH_FLUSH_WAL = NativeLibrary.guardedDowncall(
        "rocksdb_transactiondb_flush_wal", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.JAVA_BYTE, ValueLayout.ADDRESS), Receiver.OWN, TransactionDB.class
    );
    /// `char* rocksdb_transactiondb_property_value(rocksdb_transactiondb_t* db, const char* propname);`
    private static final MethodHandle MH_PROPERTY_VALUE = NativeLibrary.guardedDowncall(
        "rocksdb_transactiondb_property_value", FunctionDescriptor.of(ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.ADDRESS), Receiver.OWN, TransactionDB.class
    );
    /// `int rocksdb_transactiondb_property_int(rocksdb_transactiondb_t* db, const char* propname, uint64_t* out_val);`
    private static final MethodHandle MH_PROPERTY_INT = NativeLibrary.guardedDowncall(
        "rocksdb_transactiondb_property_int", FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.ADDRESS), Receiver.OWN, TransactionDB.class
    );
    /// `rocksdb_column_family_handle_t* rocksdb_transactiondb_create_column_family(rocksdb_transactiondb_t* txn_db, const rocksdb_options_t* column_family_options, const char* column_family_name, char** errptr);`
    private static final MethodHandle MH_CREATE_CF = NativeLibrary.downcall(
        "rocksdb_transactiondb_create_column_family", FunctionDescriptor.of(ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.ADDRESS)
    );

    // Direct (non-transactional) operations on the TransactionDB
    /// `void rocksdb_transactiondb_put(rocksdb_transactiondb_t* txn_db, const rocksdb_writeoptions_t* options, const char* key, size_t klen, const char* val, size_t vlen, char** errptr);`
    private static final MethodHandle MH_PUT = NativeLibrary.guardedDowncall(
        "rocksdb_transactiondb_put", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.ADDRESS, NativeCalls.SIZE_T, ValueLayout.ADDRESS, NativeCalls.SIZE_T, ValueLayout.ADDRESS), Receiver.OWN, TransactionDB.class, WriteOptions.class
    );
    /// `void rocksdb_transactiondb_delete(rocksdb_transactiondb_t* txn_db, const rocksdb_writeoptions_t* options, const char* key, size_t klen, char** errptr);`
    private static final MethodHandle MH_DELETE = NativeLibrary.guardedDowncall(
        "rocksdb_transactiondb_delete", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.ADDRESS, NativeCalls.SIZE_T, ValueLayout.ADDRESS), Receiver.OWN, TransactionDB.class, WriteOptions.class
    );
    /// `void rocksdb_transactiondb_merge(rocksdb_transactiondb_t* txn_db, const rocksdb_writeoptions_t* options, const char* key, size_t klen, const char* val, size_t vlen, char** errptr);`
    private static final MethodHandle MH_MERGE = NativeLibrary.guardedDowncall(
        "rocksdb_transactiondb_merge", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.ADDRESS, NativeCalls.SIZE_T, ValueLayout.ADDRESS, NativeCalls.SIZE_T, ValueLayout.ADDRESS), Receiver.OWN, TransactionDB.class, WriteOptions.class
    );
    /// `rocksdb_pinnableslice_t* rocksdb_transactiondb_get_pinned(rocksdb_transactiondb_t* txn_db, const rocksdb_readoptions_t* options, const char* key, size_t klen, char** errptr);`
    private static final MethodHandle MH_GET_PINNED = NativeLibrary.downcall(
        "rocksdb_transactiondb_get_pinned", FunctionDescriptor.of(ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.ADDRESS, NativeCalls.SIZE_T, ValueLayout.ADDRESS)
    );

    // Column-family variants
    /// `void rocksdb_transactiondb_put_cf(rocksdb_transactiondb_t* txn_db, const rocksdb_writeoptions_t* options, rocksdb_column_family_handle_t* column_family, const char* key, size_t keylen, const char* val, size_t vallen, char** errptr);`
    private static final MethodHandle MH_PUT_CF = NativeLibrary.guardedDowncall(
        "rocksdb_transactiondb_put_cf", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.ADDRESS, NativeCalls.SIZE_T, ValueLayout.ADDRESS, NativeCalls.SIZE_T, ValueLayout.ADDRESS), Receiver.OWN, TransactionDB.class, WriteOptions.class, ColumnFamilyHandle.class
    );
    /// `void rocksdb_transactiondb_delete_cf(rocksdb_transactiondb_t* txn_db, const rocksdb_writeoptions_t* options, rocksdb_column_family_handle_t* column_family, const char* key, size_t keylen, char** errptr);`
    private static final MethodHandle MH_DELETE_CF = NativeLibrary.guardedDowncall(
        "rocksdb_transactiondb_delete_cf", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.ADDRESS, NativeCalls.SIZE_T, ValueLayout.ADDRESS), Receiver.OWN, TransactionDB.class, WriteOptions.class, ColumnFamilyHandle.class
    );
    /// `void rocksdb_transactiondb_merge_cf(rocksdb_transactiondb_t* txn_db, const rocksdb_writeoptions_t* options, rocksdb_column_family_handle_t* column_family, const char* key, size_t klen, const char* val, size_t vlen, char** errptr);`
    private static final MethodHandle MH_MERGE_CF = NativeLibrary.guardedDowncall(
        "rocksdb_transactiondb_merge_cf", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.ADDRESS, NativeCalls.SIZE_T, ValueLayout.ADDRESS, NativeCalls.SIZE_T, ValueLayout.ADDRESS), Receiver.OWN, TransactionDB.class, WriteOptions.class, ColumnFamilyHandle.class
    );
    /// `rocksdb_pinnableslice_t* rocksdb_transactiondb_get_pinned_cf(rocksdb_transactiondb_t* txn_db, const rocksdb_readoptions_t* options, rocksdb_column_family_handle_t* column_family, const char* key, size_t keylen, char** errptr);`
    private static final MethodHandle MH_GET_PINNED_CF = NativeLibrary.downcall(
        "rocksdb_transactiondb_get_pinned_cf", FunctionDescriptor.of(ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.ADDRESS, NativeCalls.SIZE_T, ValueLayout.ADDRESS)
    );
    /// `rocksdb_iterator_t* rocksdb_transactiondb_create_iterator_cf(rocksdb_transactiondb_t* txn_db, const rocksdb_readoptions_t* options, rocksdb_column_family_handle_t* column_family);`
    private static final MethodHandle MH_CREATE_ITERATOR_CF = NativeLibrary.downcall(
        "rocksdb_transactiondb_create_iterator_cf", FunctionDescriptor.of(ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.ADDRESS)
    );
    /// `void rocksdb_transactiondb_flush_cf(rocksdb_transactiondb_t* txn_db, const rocksdb_flushoptions_t* options, rocksdb_column_family_handle_t* column_family, char** errptr);`
    private static final MethodHandle MH_FLUSH_CF = NativeLibrary.guardedDowncall(
        "rocksdb_transactiondb_flush_cf", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.ADDRESS), Receiver.OWN, TransactionDB.class, FlushOptions.class, ColumnFamilyHandle.class
    );

    // -----------------------------------------------------------------------
    // Instance state
    // -----------------------------------------------------------------------

    private final WriteOptions writeOpts; // default write options for direct ops
    private final ReadOptions readOpts;  // default read options for direct ops

    TransactionDB(MemorySegment ptr, MemorySegment baseDb) {
        super(ptr, baseDb);
        this.writeOpts = WriteOptions.DEFAULTS;
        this.readOpts = ReadOptions.DEFAULTS;
    }

    // -----------------------------------------------------------------------
    // Flush
    // -----------------------------------------------------------------------

    /// Flushes all memtable data to SST files on disk.
    /// Blocks until the flush completes when [FlushOptions#isWait()] is `true`.
    ///
    /// @param flushOptions options controlling flush behavior
    public void flush(FlushOptions flushOptions) {
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment err = NativeCalls.errHolder(arena);
            MH_FLUSH.invokeExact(this, flushOptions, err);
            NativeCalls.checkError(err);
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("flush failed", t);
        }
    }

    /// Flushes the WAL (write-ahead log) to disk.
    ///
    /// @param sync if `true`, performs an `fsync` after writing
    public void flushWal(boolean sync) {
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment err = NativeCalls.errHolder(arena);
            MH_FLUSH_WAL.invokeExact(this, NativeCalls.toByte(sync), err);
            NativeCalls.checkError(err);
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("flushWal failed", t);
        }
    }

    // -----------------------------------------------------------------------
    // Snapshot
    // -----------------------------------------------------------------------

    /// Creates a snapshot of the current TransactionDB state.
    /// The returned snapshot must be closed after use.
    ///
    /// @return a new [Snapshot]; caller must close it
    public Snapshot getSnapshot() {
        // Explicit section, not a guarded handle: it spans the child's registration, so a close cannot sweep the children between the
        // downcall and the registration and leak it.
        int token = enter();
        try {
            MemorySegment snapPtr = (MemorySegment) MH_CREATE_SNAPSHOT.invokeExact(ptr());
            return new Snapshot(this, ptr(), snapPtr);
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("getSnapshot failed", t);
        } finally {
            exit(token);
        }
    }

    // -----------------------------------------------------------------------
    // Transaction API
    // -----------------------------------------------------------------------

    /// Begins a new transaction using the supplied write options and default
    /// transaction options.
    ///
    /// @param writeOptions write options for the transaction
    /// @return a new [Transaction]; caller must commit or rollback and close it
    public Transaction beginTransaction(WriteOptions writeOptions) {
        return beginTransaction(writeOptions, TransactionOptions.DEFAULTS);
    }

    /// Begins a new transaction using the supplied write options and transaction options.
    ///
    /// @param writeOptions write options for the transaction
    /// @param txnOptions   transaction-specific options
    /// @return a new [Transaction]; caller must commit or rollback and close it
    public Transaction beginTransaction(WriteOptions writeOptions, TransactionOptions txnOptions) {
        // Explicit section, not a guarded handle: it spans the child's registration, so a close cannot sweep the children between the
        // downcall and the registration and leak it.
        int token = enter();
        try {
            MemorySegment txnPtr = (MemorySegment) MH_BEGIN.invokeExact(
                    ptr(), writeOptions.ptr(), txnOptions.ptr(), MemorySegment.NULL);
            return new Transaction(this, txnPtr, txnOptions.getSetSnapshot());
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("beginTransaction failed", t);
        } finally {
            exit(token);
        }
    }

    // -----------------------------------------------------------------------
    // Direct (non-transactional) operations
    // -----------------------------------------------------------------------

    /// Direct put, bypassing any active transaction. Slow path: allocates native memory.
    ///
    /// @param key   the key to store
    /// @param value the value to associate with the key
    public void put(byte[] key, byte[] value) {
        put(writeOpts, key, value);
    }

    /// [#put(byte\[\], byte\[\])] with explicit [WriteOptions].
    ///
    /// @param writeOptions write options, e.g. to disable the WAL for this write
    /// @param key          the key to store
    /// @param value        the value to associate with the key
    public void put(WriteOptions writeOptions, byte[] key, byte[] value) {
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment err = NativeCalls.errHolder(arena);
            MemorySegment k = NativeCalls.toNative(arena, key);
            MemorySegment v = NativeCalls.toNative(arena, value);
            MH_PUT.invokeExact(this, writeOptions, k, (long) key.length, v, (long) value.length, err);
            NativeCalls.checkError(err);
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("put failed", t);
        }
    }

    /// Zero-copy put: wraps the direct buffers' native memory without heap→native copy.
    ///
    /// @param key   direct [ByteBuffer] containing the key
    /// @param value direct [ByteBuffer] containing the value
    public void put(ByteBuffer key, ByteBuffer value) {
        put(writeOpts, key, value);
    }

    /// [#put(ByteBuffer, ByteBuffer)] with explicit [WriteOptions].
    ///
    /// @param writeOptions write options, e.g. to disable the WAL for this write
    /// @param key          direct [ByteBuffer] containing the key
    /// @param value        direct [ByteBuffer] containing the value
    public void put(WriteOptions writeOptions, ByteBuffer key, ByteBuffer value) {
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment err = NativeCalls.errHolder(arena);
            MH_PUT.invokeExact(this, writeOptions,
                    MemorySegment.ofBuffer(key), (long) key.remaining(),
                    MemorySegment.ofBuffer(value), (long) value.remaining(),
                    err);
            NativeCalls.checkError(err);
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("put failed", t);
        }
    }

    /// Zero-copy put: caller supplies pre-allocated native segments.
    ///
    /// @param key   native segment containing the key
    /// @param value native segment containing the value
    public void put(MemorySegment key, MemorySegment value) {
        put(writeOpts, key, value);
    }

    /// [#put(MemorySegment, MemorySegment)] with explicit [WriteOptions].
    ///
    /// @param writeOptions write options, e.g. to disable the WAL for this write
    /// @param key          native segment containing the key
    /// @param value        native segment containing the value
    public void put(WriteOptions writeOptions, MemorySegment key, MemorySegment value) {
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment err = NativeCalls.errHolder(arena);
            MH_PUT.invokeExact(this, writeOptions, key, key.byteSize(), value, value.byteSize(), err);
            NativeCalls.checkError(err);
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("put failed", t);
        }
    }

    /// Direct merge, bypassing any active transaction. Slow path: allocates native memory.
    ///
    /// @param key   the key to merge into
    /// @param value the merge operand
    public void merge(byte[] key, byte[] value) {
        try (Arena arena = Arena.ofConfined()) {
            merge(arena, writeOpts, NativeCalls.toNative(arena, key), NativeCalls.toNative(arena, value));
        }
    }

    /// [#merge(byte\[\], byte\[\])] with explicit [WriteOptions].
    ///
    /// @param writeOptions write options, e.g. to disable the WAL for this write
    /// @param key          the key to merge into
    /// @param value        the merge operand
    public void merge(WriteOptions writeOptions, byte[] key, byte[] value) {
        try (Arena arena = Arena.ofConfined()) {
            merge(arena, writeOptions, NativeCalls.toNative(arena, key), NativeCalls.toNative(arena, value));
        }
    }

    /// Zero-copy merge: wraps the direct buffers' native memory without heap→native copy.
    ///
    /// @param key   direct [ByteBuffer] containing the key
    /// @param value direct [ByteBuffer] containing the merge operand
    public void merge(ByteBuffer key, ByteBuffer value) {
        try (Arena arena = Arena.ofConfined()) {
            merge(arena, writeOpts, MemorySegment.ofBuffer(key), MemorySegment.ofBuffer(value));
        }
    }

    /// [#merge(ByteBuffer, ByteBuffer)] with explicit [WriteOptions].
    ///
    /// @param writeOptions write options, e.g. to disable the WAL for this write
    /// @param key          direct [ByteBuffer] containing the key
    /// @param value        direct [ByteBuffer] containing the merge operand
    public void merge(WriteOptions writeOptions, ByteBuffer key, ByteBuffer value) {
        try (Arena arena = Arena.ofConfined()) {
            merge(arena, writeOptions, MemorySegment.ofBuffer(key), MemorySegment.ofBuffer(value));
        }
    }

    /// Zero-copy merge: caller supplies pre-allocated native segments.
    ///
    /// @param key   native segment containing the key
    /// @param value native segment containing the merge operand
    public void merge(MemorySegment key, MemorySegment value) {
        try (Arena arena = Arena.ofConfined()) {
            merge(arena, writeOpts, key, value);
        }
    }

    /// [#merge(MemorySegment, MemorySegment)] with explicit [WriteOptions].
    ///
    /// @param writeOptions write options, e.g. to disable the WAL for this write
    /// @param key          native segment containing the key
    /// @param value        native segment containing the merge operand
    public void merge(WriteOptions writeOptions, MemorySegment key, MemorySegment value) {
        try (Arena arena = Arena.ofConfined()) {
            merge(arena, writeOptions, key, value);
        }
    }

    /// Merge core using the caller's arena — every tier above builds its segments then delegates here.
    private void merge(Arena arena, WriteOptions writeOptions, MemorySegment key, MemorySegment value) {
        try {
            MemorySegment err = NativeCalls.errHolder(arena);
            MH_MERGE.invokeExact(this, writeOptions, key, key.byteSize(), value, value.byteSize(), err);
            NativeCalls.checkError(err);
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("merge failed", t);
        }
    }

    /// Direct get with explicit ReadOptions (e.g. for snapshot-pinned reads), via PinnableSlice.
    /// Returns `null` if not found.
    ///
    /// @param readOptions read options (e.g. snapshot)
    /// @param key         the key to look up
    /// @return value bytes, or `null` if not found
    public byte[] get(ReadOptions readOptions, byte[] key) {
        // Explicit section, not a guarded handle: it spans the pinned value, which points into the database, until it is consumed.
        int token = enter();
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment err = NativeCalls.errHolder(arena);
            MemorySegment pin = (MemorySegment) MH_GET_PINNED.invokeExact(
                    ptr(), readOptions.readPtr(),
                    NativeCalls.toNative(arena, key), (long) key.length, err);
            NativeCalls.checkError(err);
            if (MemorySegment.NULL.equals(pin)) {
                return null;
            }
            try (PinnableSlice slice = PinnableSlice.wrap(pin)) {
                return slice.toByteArray(err);
            }
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("get failed", t);
        } finally {
            exit(token);
        }
    }

    /// Direct get, reading committed data only, via PinnableSlice. Returns `null` if not found.
    /// Slow path.
    ///
    /// @param key the key to look up
    /// @return value bytes, or `null` if not found
    public byte[] get(byte[] key) {
        // Explicit section, not a guarded handle: it spans the pinned value, which points into the database, until it is consumed.
        int token = enter();
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment err = NativeCalls.errHolder(arena);
            MemorySegment pin = (MemorySegment) MH_GET_PINNED.invokeExact(
                    ptr(), readOpts.readPtr(),
                    NativeCalls.toNative(arena, key), (long) key.length, err);
            NativeCalls.checkError(err);
            if (MemorySegment.NULL.equals(pin)) {
                return null;
            }
            try (PinnableSlice slice = PinnableSlice.wrap(pin)) {
                return slice.toByteArray(err);
            }
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("get failed", t);
        } finally {
            exit(token);
        }
    }

    /// Single-copy get + direct output [ByteBuffer], via PinnableSlice. Copies nothing
    /// into `value` when its remaining capacity is too small.
    ///
    /// @param key   direct [ByteBuffer] containing the key
    /// @param value direct [ByteBuffer] to write the value into
    /// @return [CopyResult.Copied] if copied, [CopyResult.NotEnoughCapacity] if `value` is too
    /// small, or [CopyResult.NotFound] if the key is absent
    @CheckReturnValue
    public CopyResult get(ByteBuffer key, ByteBuffer value) {
        // Explicit section, not a guarded handle: it spans the pinned value, which points into the database, until it is consumed.
        int token = enter();
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment err = NativeCalls.errHolder(arena);
            MemorySegment pin = (MemorySegment) MH_GET_PINNED.invokeExact(
                    ptr(), readOpts.readPtr(),
                    MemorySegment.ofBuffer(key), (long) key.remaining(), err);
            NativeCalls.checkError(err);
            if (MemorySegment.NULL.equals(pin)) {
                return CopyResult.NotFound.INSTANCE;
            }
            try (PinnableSlice slice = PinnableSlice.wrap(pin)) {
                return slice.copyInto(value, err);
            }
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("get failed", t);
        } finally {
            exit(token);
        }
    }

    /// Single-copy get into a caller-supplied native segment, via PinnableSlice. Copies
    /// nothing into `value` when its capacity is too small.
    ///
    /// @param key   native segment containing the key
    /// @param value native segment to write the value into
    /// @return [CopyResult.Copied] if copied, [CopyResult.NotEnoughCapacity] if `value` is too
    /// small, or [CopyResult.NotFound] if the key is absent
    @CheckReturnValue
    public CopyResult get(MemorySegment key, MemorySegment value) {
        // Explicit section, not a guarded handle: it spans the pinned value, which points into the database, until it is consumed.
        int token = enter();
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment err = NativeCalls.errHolder(arena);
            MemorySegment pin = (MemorySegment) MH_GET_PINNED.invokeExact(
                    ptr(), readOpts.readPtr(), key, key.byteSize(), err);
            NativeCalls.checkError(err);
            if (MemorySegment.NULL.equals(pin)) {
                return CopyResult.NotFound.INSTANCE;
            }
            try (PinnableSlice slice = PinnableSlice.wrap(pin)) {
                return slice.copyInto(value, value.byteSize(), err);
            }
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("get failed", t);
        } finally {
            exit(token);
        }
    }

    /// Scoped zero-copy get: reads `key` via `rocksdb_transactiondb_get_pinned` and passes
    /// a read-only view of the value directly to `fn`, with no intermediate copy.
    ///
    /// The view passed to `fn` is bound to an arena that is closed the moment `fn`
    /// returns, so it must not be retained beyond the call — doing so throws
    /// `IllegalStateException` (used after this call returns) or `WrongThreadException`
    /// (used from another thread) rather than reading freed memory.
    ///
    /// @param <R> the type produced by `fn`
    /// @param key native segment containing the key
    /// @param fn  callback invoked with a zero-copy view of the pinned value
    /// @throws NullPointerException if `fn` returns `null`
    /// @return the result of `fn`, or `null` if `key` is absent
    public <R> R get(MemorySegment key, Mapper<R> fn) {
        // Explicit section, not a guarded handle: it spans the pinned value, which points into the database, until it is consumed.
        int token = enter();
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment err = NativeCalls.errHolder(arena);
            MemorySegment pin;
            try {
                pin = (MemorySegment) MH_GET_PINNED.invokeExact(ptr(), readOpts.readPtr(), key, key.byteSize(), err);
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
            exit(token);
        }
    }

    // -----------------------------------------------------------------------
    // DB Properties
    // -----------------------------------------------------------------------
    //
    /// Returns the value of a DB property as a string, or [Optional#empty()] if not supported.
    ///
    /// @param property the property to query
    /// @return the property value, or empty if not supported
    public Optional<String> getProperty(Property property) {
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment propSeg = arena.allocateFrom(property.propertyName());
            MemorySegment result = (MemorySegment) MH_PROPERTY_VALUE.invokeExact(this, propSeg);
            return NativeCalls.toOptionalString(result);
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("getProperty failed", t);
        }
    }

    /// Returns the value of a numeric DB property, or [OptionalLong#empty()] if not supported.
    ///
    /// @param property the property to query
    /// @return the numeric property value, or empty if not supported
    public OptionalLong getLongProperty(Property property) {
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment propSeg = arena.allocateFrom(property.propertyName());
            MemorySegment out = arena.allocate(ValueLayout.JAVA_LONG);
            int rc = (int) MH_PROPERTY_INT.invokeExact(this, propSeg, out);
            if (rc != 0) {
                return OptionalLong.empty();
            }
            return OptionalLong.of(out.get(ValueLayout.JAVA_LONG, 0));
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("getLongProperty failed", t);
        }
    }

    /// Direct delete, bypassing any active transaction. Slow path.
    ///
    /// @param key the key to remove
    public void delete(byte[] key) {
        delete(writeOpts, key);
    }

    /// [#delete(byte\[\])] with explicit [WriteOptions].
    ///
    /// @param writeOptions write options, e.g. to disable the WAL for this write
    /// @param key          the key to remove
    public void delete(WriteOptions writeOptions, byte[] key) {
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment err = NativeCalls.errHolder(arena);
            MemorySegment k = NativeCalls.toNative(arena, key);
            MH_DELETE.invokeExact(this, writeOptions, k, (long) key.length, err);
            NativeCalls.checkError(err);
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("delete failed", t);
        }
    }

    /// Zero-copy for direct [ByteBuffer]s.
    ///
    /// @param key direct [ByteBuffer] containing the key to remove
    public void delete(ByteBuffer key) {
        delete(writeOpts, key);
    }

    /// [#delete(ByteBuffer)] with explicit [WriteOptions].
    ///
    /// @param writeOptions write options, e.g. to disable the WAL for this write
    /// @param key          direct [ByteBuffer] containing the key to remove
    public void delete(WriteOptions writeOptions, ByteBuffer key) {
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment err = NativeCalls.errHolder(arena);
            MH_DELETE.invokeExact(this, writeOptions,
                    MemorySegment.ofBuffer(key), (long) key.remaining(), err);
            NativeCalls.checkError(err);
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("delete failed", t);
        }
    }

    /// Zero-copy native-first path.
    ///
    /// @param key native segment containing the key to remove
    public void delete(MemorySegment key) {
        delete(writeOpts, key);
    }

    /// [#delete(MemorySegment)] with explicit [WriteOptions].
    ///
    /// @param writeOptions write options, e.g. to disable the WAL for this write
    /// @param key          native segment containing the key to remove
    public void delete(WriteOptions writeOptions, MemorySegment key) {
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment err = NativeCalls.errHolder(arena);
            MH_DELETE.invokeExact(this, writeOptions, key, key.byteSize(), err);
            NativeCalls.checkError(err);
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("delete failed", t);
        }
    }

    // -----------------------------------------------------------------------
    // Column family management
    // -----------------------------------------------------------------------

    /// Creates a new column family described by `descriptor` and returns its handle.
    /// Uses `rocksdb_transactiondb_create_column_family` so the handle is registered
    /// with this `txn_db`'s own column-family lookup — creating it via the base `rocksdb_t*`
    /// instead would leave every `*_cf` transaction operation unable to find it.
    ///
    /// @param descriptor name and options for the new column family
    /// @return handle to the newly created column family; owned by this database
    /// @throws IllegalArgumentException if `descriptor` carries a TTL
    public ColumnFamilyHandle createColumnFamily(ColumnFamilyDescriptor descriptor) {
        descriptor.requireNoTtl();
        // Explicit section, not a guarded handle: it spans the child's registration, so a close cannot sweep the children between the
        // downcall and the registration and leak it.
        int token = enter();
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment err = NativeCalls.errHolder(arena);
            MemorySegment nameSeg = descriptor.name().toNative(arena);
            MemorySegment handle = (MemorySegment) MH_CREATE_CF.invokeExact(
                    ptr(), descriptor.options().ptr(), nameSeg, err);
            NativeCalls.checkError(err);
            return addColumnFamily(descriptor.name(), handle);
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("createColumnFamily failed", t);
        } finally {
            exit(token);
        }
    }

    /// Drops the column family identified by `handle`.
    /// The handle is released by this call and no longer valid for reads/writes: a later call with it throws
    /// [IllegalStateException]. Calls on other threads that already use the handle finish first, so this waits for
    /// the longest of them (an unrelated long call on this database counts too).
    ///
    /// @param handle handle of the column family to drop
    /// @throws IllegalArgumentException if `handle` does not belong to this database
    /// @throws IllegalStateException    if called from inside a callback this library is running
    public void dropColumnFamily(ColumnFamilyHandle handle) {
        RocksDBWriteOperationsBindings.dropCf(this, handle);
    }

    // -----------------------------------------------------------------------
    // Put — column family overloads
    // -----------------------------------------------------------------------

    /// Stores `value` under `key` in `cf`, bypassing any active transaction. Slow path.
    ///
    /// @param cf    target column family
    /// @param key   the key to store
    /// @param value the value to associate with the key
    public void put(ColumnFamilyHandle cf, byte[] key, byte[] value) {
        put(cf, writeOpts, key, value);
    }

    /// [#put(ColumnFamilyHandle, byte\[\], byte\[\])] with explicit [WriteOptions].
    ///
    /// @param cf           target column family
    /// @param writeOptions write options, e.g. to disable the WAL for this write
    /// @param key          the key to store
    /// @param value        the value to associate with the key
    public void put(ColumnFamilyHandle cf, WriteOptions writeOptions, byte[] key, byte[] value) {
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment err = NativeCalls.errHolder(arena);
            MH_PUT_CF.invokeExact(this, writeOptions, cf,
                    NativeCalls.toNative(arena, key), (long) key.length,
                    NativeCalls.toNative(arena, value), (long) value.length, err);
            NativeCalls.checkError(err);
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("put failed", t);
        }
    }

    /// Zero-copy put into `cf` for direct [ByteBuffer]s.
    ///
    /// @param cf    target column family
    /// @param key   direct [ByteBuffer] containing the key
    /// @param value direct [ByteBuffer] containing the value
    public void put(ColumnFamilyHandle cf, ByteBuffer key, ByteBuffer value) {
        put(cf, writeOpts, key, value);
    }

    /// [#put(ColumnFamilyHandle, ByteBuffer, ByteBuffer)] with explicit [WriteOptions].
    ///
    /// @param cf           target column family
    /// @param writeOptions write options, e.g. to disable the WAL for this write
    /// @param key          direct [ByteBuffer] containing the key
    /// @param value        direct [ByteBuffer] containing the value
    public void put(ColumnFamilyHandle cf, WriteOptions writeOptions, ByteBuffer key, ByteBuffer value) {
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment err = NativeCalls.errHolder(arena);
            MH_PUT_CF.invokeExact(this, writeOptions, cf,
                    MemorySegment.ofBuffer(key), (long) key.remaining(),
                    MemorySegment.ofBuffer(value), (long) value.remaining(), err);
            NativeCalls.checkError(err);
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("put failed", t);
        }
    }

    /// Zero-copy put into `cf` for [MemorySegment]s.
    ///
    /// @param cf    target column family
    /// @param key   native segment containing the key
    /// @param value native segment containing the value
    public void put(ColumnFamilyHandle cf, MemorySegment key, MemorySegment value) {
        put(cf, writeOpts, key, value);
    }

    /// [#put(ColumnFamilyHandle, MemorySegment, MemorySegment)] with explicit [WriteOptions].
    ///
    /// @param cf           target column family
    /// @param writeOptions write options, e.g. to disable the WAL for this write
    /// @param key          native segment containing the key
    /// @param value        native segment containing the value
    public void put(ColumnFamilyHandle cf, WriteOptions writeOptions, MemorySegment key, MemorySegment value) {
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment err = NativeCalls.errHolder(arena);
            MH_PUT_CF.invokeExact(this, writeOptions, cf,
                    key, key.byteSize(), value, value.byteSize(), err);
            NativeCalls.checkError(err);
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("put failed", t);
        }
    }

    // -----------------------------------------------------------------------
    // Merge — column family overloads
    // -----------------------------------------------------------------------

    /// Merges `value` into `key` in `cf`, bypassing any active transaction. Slow path.
    ///
    /// @param cf    target column family
    /// @param key   the key to merge into
    /// @param value the merge operand
    public void merge(ColumnFamilyHandle cf, byte[] key, byte[] value) {
        try (Arena arena = Arena.ofConfined()) {
            merge(arena, cf, writeOpts, NativeCalls.toNative(arena, key), NativeCalls.toNative(arena, value));
        }
    }

    /// [#merge(ColumnFamilyHandle, byte\[\], byte\[\])] with explicit [WriteOptions].
    ///
    /// @param cf           target column family
    /// @param writeOptions write options, e.g. to disable the WAL for this write
    /// @param key          the key to merge into
    /// @param value        the merge operand
    public void merge(ColumnFamilyHandle cf, WriteOptions writeOptions, byte[] key, byte[] value) {
        try (Arena arena = Arena.ofConfined()) {
            merge(arena, cf, writeOptions, NativeCalls.toNative(arena, key), NativeCalls.toNative(arena, value));
        }
    }

    /// Zero-copy merge into `cf` for direct [ByteBuffer]s.
    ///
    /// @param cf    target column family
    /// @param key   direct [ByteBuffer] containing the key
    /// @param value direct [ByteBuffer] containing the merge operand
    public void merge(ColumnFamilyHandle cf, ByteBuffer key, ByteBuffer value) {
        try (Arena arena = Arena.ofConfined()) {
            merge(arena, cf, writeOpts, MemorySegment.ofBuffer(key), MemorySegment.ofBuffer(value));
        }
    }

    /// [#merge(ColumnFamilyHandle, ByteBuffer, ByteBuffer)] with explicit [WriteOptions].
    ///
    /// @param cf           target column family
    /// @param writeOptions write options, e.g. to disable the WAL for this write
    /// @param key          direct [ByteBuffer] containing the key
    /// @param value        direct [ByteBuffer] containing the merge operand
    public void merge(ColumnFamilyHandle cf, WriteOptions writeOptions, ByteBuffer key, ByteBuffer value) {
        try (Arena arena = Arena.ofConfined()) {
            merge(arena, cf, writeOptions, MemorySegment.ofBuffer(key), MemorySegment.ofBuffer(value));
        }
    }

    /// Zero-copy merge into `cf` for [MemorySegment]s.
    ///
    /// @param cf    target column family
    /// @param key   native segment containing the key
    /// @param value native segment containing the merge operand
    public void merge(ColumnFamilyHandle cf, MemorySegment key, MemorySegment value) {
        try (Arena arena = Arena.ofConfined()) {
            merge(arena, cf, writeOpts, key, value);
        }
    }

    /// [#merge(ColumnFamilyHandle, MemorySegment, MemorySegment)] with explicit [WriteOptions].
    ///
    /// @param cf           target column family
    /// @param writeOptions write options, e.g. to disable the WAL for this write
    /// @param key          native segment containing the key
    /// @param value        native segment containing the merge operand
    public void merge(ColumnFamilyHandle cf, WriteOptions writeOptions, MemorySegment key, MemorySegment value) {
        try (Arena arena = Arena.ofConfined()) {
            merge(arena, cf, writeOptions, key, value);
        }
    }

    /// Merge-into-cf core using the caller's arena — every tier above delegates here.
    private void merge(Arena arena, ColumnFamilyHandle cf, WriteOptions writeOptions, MemorySegment key, MemorySegment value) {
        try {
            MemorySegment err = NativeCalls.errHolder(arena);
            MH_MERGE_CF.invokeExact(this, writeOptions, cf,
                    key, key.byteSize(), value, value.byteSize(), err);
            NativeCalls.checkError(err);
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("merge failed", t);
        }
    }

    // -----------------------------------------------------------------------
    // Get — column family overloads
    // -----------------------------------------------------------------------

    /// Get from `cf` via PinnableSlice. Returns `null` if not found.
    ///
    /// @param cf  target column family
    /// @param key the key to look up
    /// @return value bytes, or `null` if not found
    public byte[] get(ColumnFamilyHandle cf, byte[] key) {
        return get(cf, readOpts, key);
    }

    /// Get from `cf` with explicit [ReadOptions]. Returns `null` if not found.
    ///
    /// @param cf          target column family
    /// @param readOptions read options (e.g. snapshot)
    /// @param key         the key to look up
    /// @return value bytes, or `null` if not found
    public byte[] get(ColumnFamilyHandle cf, ReadOptions readOptions, byte[] key) {
        // Explicit section, not a guarded handle: it spans the pinned value, which points into the database, until it is consumed.
        int token = enter();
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
            throw NativeCalls.wrapInvokeFailure("get failed", t);
        } finally {
            exit(token);
        }
    }

    /// Single-copy get from `cf` into a direct [ByteBuffer], via PinnableSlice.
    /// Copies nothing into `value` when its remaining capacity is too small.
    ///
    /// @param cf    target column family
    /// @param key   direct [ByteBuffer] containing the key
    /// @param value direct [ByteBuffer] to write the value into
    /// @return [CopyResult.Copied] if copied, [CopyResult.NotEnoughCapacity] if `value` is too
    /// small, or [CopyResult.NotFound] if the key is absent
    @CheckReturnValue
    public CopyResult get(ColumnFamilyHandle cf, ByteBuffer key, ByteBuffer value) {
        // Explicit section, not a guarded handle: it spans the pinned value, which points into the database, until it is consumed.
        int token = enter();
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment err = NativeCalls.errHolder(arena);
            MemorySegment pin = (MemorySegment) MH_GET_PINNED_CF.invokeExact(
                    ptr(), readOpts.readPtr(), cf.ptr(),
                    MemorySegment.ofBuffer(key), (long) key.remaining(), err);
            NativeCalls.checkError(err);
            if (MemorySegment.NULL.equals(pin)) {
                return CopyResult.NotFound.INSTANCE;
            }
            try (PinnableSlice slice = PinnableSlice.wrap(pin)) {
                return slice.copyInto(value, err);
            }
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("get failed", t);
        } finally {
            exit(token);
        }
    }

    /// Single-copy get from `cf` into a caller-supplied native segment, via PinnableSlice.
    /// Copies nothing into `value` when its capacity is too small.
    ///
    /// @param cf    target column family
    /// @param key   native segment containing the key
    /// @param value native segment to write the value into
    /// @return [CopyResult.Copied] if copied, [CopyResult.NotEnoughCapacity] if `value` is too
    /// small, or [CopyResult.NotFound] if the key is absent
    @CheckReturnValue
    public CopyResult get(ColumnFamilyHandle cf, MemorySegment key, MemorySegment value) {
        // Explicit section, not a guarded handle: it spans the pinned value, which points into the database, until it is consumed.
        int token = enter();
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment err = NativeCalls.errHolder(arena);
            MemorySegment pin = (MemorySegment) MH_GET_PINNED_CF.invokeExact(
                    ptr(), readOpts.readPtr(), cf.ptr(), key, key.byteSize(), err);
            NativeCalls.checkError(err);
            if (MemorySegment.NULL.equals(pin)) {
                return CopyResult.NotFound.INSTANCE;
            }
            try (PinnableSlice slice = PinnableSlice.wrap(pin)) {
                return slice.copyInto(value, value.byteSize(), err);
            }
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("get failed", t);
        } finally {
            exit(token);
        }
    }

    /// Scoped zero-copy get from `cf`. See [#get(MemorySegment, Mapper)] for
    /// the lifetime contract on the view passed to `fn`.
    ///
    /// @param <R> the type produced by `fn`
    /// @param cf  target column family
    /// @param key native segment containing the key
    /// @param fn  callback invoked with a zero-copy view of the pinned value
    /// @throws NullPointerException if `fn` returns `null`
    /// @return the result of `fn`, or `null` if `key` is absent
    public <R> R get(ColumnFamilyHandle cf, MemorySegment key, Mapper<R> fn) {
        // Explicit section, not a guarded handle: it spans the pinned value, which points into the database, until it is consumed.
        int token = enter();
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment err = NativeCalls.errHolder(arena);
            MemorySegment pin;
            try {
                pin = (MemorySegment) MH_GET_PINNED_CF.invokeExact(ptr(), readOpts.readPtr(), cf.ptr(), key, key.byteSize(), err);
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
            exit(token);
        }
    }

    // -----------------------------------------------------------------------
    // Delete — column family overloads
    // -----------------------------------------------------------------------

    /// Removes `key` from `cf`, bypassing any active transaction. Slow path.
    ///
    /// @param cf  target column family
    /// @param key the key to remove
    public void delete(ColumnFamilyHandle cf, byte[] key) {
        delete(cf, writeOpts, key);
    }

    /// [#delete(ColumnFamilyHandle, byte\[\])] with explicit [WriteOptions].
    ///
    /// @param cf           target column family
    /// @param writeOptions write options, e.g. to disable the WAL for this write
    /// @param key          the key to remove
    public void delete(ColumnFamilyHandle cf, WriteOptions writeOptions, byte[] key) {
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment err = NativeCalls.errHolder(arena);
            MH_DELETE_CF.invokeExact(this, writeOptions, cf,
                    NativeCalls.toNative(arena, key), (long) key.length, err);
            NativeCalls.checkError(err);
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("delete failed", t);
        }
    }

    /// Zero-copy delete from `cf` for direct [ByteBuffer]s.
    ///
    /// @param cf  target column family
    /// @param key direct [ByteBuffer] containing the key to remove
    public void delete(ColumnFamilyHandle cf, ByteBuffer key) {
        delete(cf, writeOpts, key);
    }

    /// [#delete(ColumnFamilyHandle, ByteBuffer)] with explicit [WriteOptions].
    ///
    /// @param cf           target column family
    /// @param writeOptions write options, e.g. to disable the WAL for this write
    /// @param key          direct [ByteBuffer] containing the key to remove
    public void delete(ColumnFamilyHandle cf, WriteOptions writeOptions, ByteBuffer key) {
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment err = NativeCalls.errHolder(arena);
            MH_DELETE_CF.invokeExact(this, writeOptions, cf,
                    MemorySegment.ofBuffer(key), (long) key.remaining(), err);
            NativeCalls.checkError(err);
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("delete failed", t);
        }
    }

    /// Zero-copy delete from `cf` for [MemorySegment]s.
    ///
    /// @param cf  target column family
    /// @param key native segment containing the key to remove
    public void delete(ColumnFamilyHandle cf, MemorySegment key) {
        delete(cf, writeOpts, key);
    }

    /// [#delete(ColumnFamilyHandle, MemorySegment)] with explicit [WriteOptions].
    ///
    /// @param cf           target column family
    /// @param writeOptions write options, e.g. to disable the WAL for this write
    /// @param key          native segment containing the key to remove
    public void delete(ColumnFamilyHandle cf, WriteOptions writeOptions, MemorySegment key) {
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment err = NativeCalls.errHolder(arena);
            MH_DELETE_CF.invokeExact(this, writeOptions, cf, key, key.byteSize(), err);
            NativeCalls.checkError(err);
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("delete failed", t);
        }
    }

    // -----------------------------------------------------------------------
    // Iterator — column family overloads
    // -----------------------------------------------------------------------

    /// Returns a new iterator scoped to `cf` using the database's default read options.
    ///
    /// @param cf target column family
    /// @return a new [RocksIterator]; caller must close it
    public RocksIterator newIterator(ColumnFamilyHandle cf) {
        // Explicit section, not a guarded handle: it spans the child's registration, so a close cannot sweep the children between the
        // downcall and the registration and leak it.
        int token = enter();
        try {
            MemorySegment iterPtr = (MemorySegment) MH_CREATE_ITERATOR_CF.invokeExact(
                    ptr(), readOpts.readPtr(), cf.ptr());
            return RocksIterator.create(this, readOpts, iterPtr);
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("newIterator failed", t);
        } finally {
            exit(token);
        }
    }

    /// Returns a new iterator scoped to `cf` with explicit [ReadOptions].
    ///
    /// @param cf          target column family
    /// @param readOptions read options (e.g. snapshot)
    /// @return a new [RocksIterator]; caller must close it
    public RocksIterator newIterator(ColumnFamilyHandle cf, ReadOptions readOptions) {
        // Explicit section, not a guarded handle: it spans the child's registration, so a close cannot sweep the children between the
        // downcall and the registration and leak it.
        int token = enter();
        try {
            MemorySegment iterPtr = (MemorySegment) MH_CREATE_ITERATOR_CF.invokeExact(
                    ptr(), readOptions.readPtr(), cf.ptr());
            return RocksIterator.create(this, readOptions, iterPtr);
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("newIterator failed", t);
        } finally {
            exit(token);
        }
    }

    // -----------------------------------------------------------------------
    // Flush — column family overloads
    // -----------------------------------------------------------------------

    /// Flushes the memtable for `cf` to SST files.
    ///
    /// @param cf           target column family
    /// @param flushOptions options controlling flush behavior
    public void flush(ColumnFamilyHandle cf, FlushOptions flushOptions) {
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment err = NativeCalls.errHolder(arena);
            MH_FLUSH_CF.invokeExact(this, flushOptions, cf, err);
            NativeCalls.checkError(err);
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("flush failed", t);
        }
    }

    // -----------------------------------------------------------------------
    // DB Properties — column family overloads
    // -----------------------------------------------------------------------

    /// Returns the value of a property for `cf`, or [Optional#empty()] if not supported.
    ///
    /// @param cf       target column family
    /// @param property the property to query
    /// @return the property value, or empty if not supported
    public Optional<String> getProperty(ColumnFamilyHandle cf, Property property) {
        return RocksDBReadOperationsBindings.getPropertyCf(this, cf, property);
    }

    /// Returns the value of a numeric property for `cf`, or [OptionalLong#empty()] if not supported.
    ///
    /// @param cf       target column family
    /// @param property the property to query
    /// @return the numeric property value, or empty if not supported
    public OptionalLong getLongProperty(ColumnFamilyHandle cf, Property property) {
        return RocksDBReadOperationsBindings.getLongPropertyCf(this, cf, property);
    }

    // -----------------------------------------------------------------------
    // AutoCloseable
    // -----------------------------------------------------------------------

    @Override
    protected void tryClose(MemorySegment ptr, MemorySegment baseDb) throws Throwable {
        releaseChildren();
        MH_CLOSE_BASE_DB.invokeExact(baseDb);
        MH_CLOSE.invokeExact(ptr);
    }

}
