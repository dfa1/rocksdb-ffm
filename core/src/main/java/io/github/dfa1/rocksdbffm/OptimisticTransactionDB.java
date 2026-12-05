package io.github.dfa1.rocksdbffm;

import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.lang.invoke.MethodHandle;

/// FFM wrapper for `rocksdb_optimistictransactiondb_t` — a RocksDB database with
/// optimistic (lock-free) transaction support.
///
/// Optimistic transactions do _not_ acquire locks on read. Instead, conflicts
/// are detected at [Transaction#commit()] time. If another writer has modified a
/// key that this transaction read or wrote since the transaction began,
/// [Transaction#commit()] throws [RocksDBException] (status "busy").
/// The caller should then abort and retry.
///
/// Direct (non-transactional) put/get/delete/merge/iterate/flush/property/CF-management
/// methods come from [RocksDBReadOperations]/[RocksDBWriteOperations] — this class has no
/// `MethodHandle`s of its own for them, unlike [TransactionDB], because there is no
/// dedicated `rocksdb_optimistictransactiondb_*` C API for direct ops: they always go
/// through the base `rocksdb_t*` ([#dbPtr()]), the same native calls [ReadWriteDB]/[TtlDB]
/// already share via those interfaces.
///
/// ```
/// try (Options opts = Options.newOptions().setCreateIfMissing(true);
///      OptimisticTransactionDB db = RocksDB.openOptimistic(path, opts)) {
///     try (WriteOptions wo = WriteOptions.newWriteOptions();
///          Transaction txn = db.beginTransaction(wo)) {
///         txn.put("key".getBytes(), "value".getBytes());
///         txn.commit(); // throws RocksDBException if conflict detected
///     }
/// }
/// ```
public final class OptimisticTransactionDB extends NativeDBWithBaseDB
        implements RocksDBReadOperations, RocksDBWriteOperations, RocksDBCompactionOperations, RocksDBMonitoringOperations, RocksDBTracingOperations {

    // -----------------------------------------------------------------------
    // Method handles unique to OptimisticTransactionDB
    // -----------------------------------------------------------------------

    /// `void rocksdb_optimistictransactiondb_close(rocksdb_optimistictransactiondb_t* otxn_db);`
    private static final MethodHandle MH_CLOSE = NativeLibrary.downcall(
        "rocksdb_optimistictransactiondb_close", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS)
    );
    /// `rocksdb_transaction_t* rocksdb_optimistictransaction_begin(rocksdb_optimistictransactiondb_t* otxn_db, const rocksdb_writeoptions_t* write_options, const rocksdb_optimistictransaction_options_t* otxn_options, rocksdb_transaction_t* old_txn);`
    private static final MethodHandle MH_BEGIN = NativeLibrary.downcall(
        "rocksdb_optimistictransaction_begin", FunctionDescriptor.of(ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.ADDRESS)
    );
    /// `void rocksdb_optimistictransactiondb_close_base_db(rocksdb_t* base_db);`
    private static final MethodHandle MH_CLOSE_BASE_DB = NativeLibrary.downcall(
        "rocksdb_optimistictransactiondb_close_base_db", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS)
    );

    OptimisticTransactionDB(MemorySegment ptr, MemorySegment baseDb) {
        super(ptr, baseDb);
    }

    // -----------------------------------------------------------------------
    // Transaction API
    // -----------------------------------------------------------------------

    /// Begins a new optimistic transaction using the supplied write options and
    /// default [OptimisticTransactionOptions].
    ///
    /// @param writeOptions write options for the transaction
    /// @return a new [Transaction]; caller must close it
    public Transaction beginTransaction(WriteOptions writeOptions) {
        return beginTransaction(writeOptions, OptimisticTransactionOptions.DEFAULTS);
    }

    /// Begins a new optimistic transaction using the supplied write options and
    /// transaction options.
    ///
    /// @param writeOptions write options for the transaction
    /// @param txnOptions   optimistic transaction options
    /// @return a new [Transaction]; caller must close it
    public Transaction beginTransaction(WriteOptions writeOptions, OptimisticTransactionOptions txnOptions) {
        // Explicit section, not a guarded handle: it spans the transaction's registration as a child, so a close cannot
        // sweep the children between the downcall and the registration and leak it.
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
    // AutoCloseable
    // -----------------------------------------------------------------------

    @Override
    protected void tryClose(MemorySegment ptr, MemorySegment baseDb) throws Throwable {
        releaseChildren();
        MH_CLOSE_BASE_DB.invokeExact(baseDb);
        MH_CLOSE.invokeExact(ptr);
    }
}
