package io.github.dfa1.rocksdbffm;

import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.lang.invoke.MethodHandle;

/// FFM wrapper for `rocksdb_optimistictransaction_options_t`.
///
/// Unlike pessimistic [TransactionOptions], there is no deadlock detection
/// or lock timeout — conflicts are detected at [Transaction#commit()] time.
public final class OptimisticTransactionOptions extends NativeObject {

    /// `rocksdb_optimistictransaction_options_t* rocksdb_optimistictransaction_options_create(void);`
    private static final MethodHandle MH_CREATE = NativeLibrary.downcall(
        "rocksdb_optimistictransaction_options_create", FunctionDescriptor.of(ValueLayout.ADDRESS)
    );
    /// `void rocksdb_optimistictransaction_options_destroy(rocksdb_optimistictransaction_options_t* opt);`
    private static final MethodHandle MH_DESTROY = NativeLibrary.downcall(
        "rocksdb_optimistictransaction_options_destroy", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS)
    );
    /// `void rocksdb_optimistictransaction_options_set_set_snapshot(rocksdb_optimistictransaction_options_t* opt, unsigned char v);`
    private static final MethodHandle MH_SET_SET_SNAPSHOT = NativeLibrary.downcall(
        "rocksdb_optimistictransaction_options_set_set_snapshot", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.JAVA_BYTE)
    );
    /// `unsigned char rocksdb_optimistictransaction_options_get_set_snapshot(rocksdb_optimistictransaction_options_t* opt);`
    private static final MethodHandle MH_GET_SET_SNAPSHOT = NativeLibrary.downcall(
        "rocksdb_optimistictransaction_options_get_set_snapshot", FunctionDescriptor.of(ValueLayout.JAVA_BYTE, ValueLayout.ADDRESS)
    );

    /// Default options for [OptimisticTransactionDB#beginTransaction(WriteOptions)]; immortal per
    /// [NativeObject#makeImmortal()]: never closed, and `close()` on it is a no-op.
    static final OptimisticTransactionOptions DEFAULTS = newOptimisticTransactionOptions().makeImmortal();

    private OptimisticTransactionOptions(MemorySegment ptr) {
        super(ptr);
    }

    /// Creates [OptimisticTransactionOptions] with RocksDB defaults.
    ///
    /// @return a new instance; caller must close it
    public static OptimisticTransactionOptions newOptimisticTransactionOptions() {
        try {
            return new OptimisticTransactionOptions((MemorySegment) MH_CREATE.invokeExact());
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("optimistic transaction options create failed", t);
        }
    }

    /// If `true`, a snapshot is taken at the start of the transaction.
    /// The transaction will then check whether any keys it reads or writes
    /// have been modified since that snapshot when [Transaction#commit()] is called.
    /// Default: `false`.
    ///
    /// @param value `true` to take a snapshot at transaction start
    /// @return `this` for chaining
    public OptimisticTransactionOptions setSetSnapshot(boolean value) {
        NativeFields.setBoolean(MH_SET_SET_SNAPSHOT, ptr(), value);
        return this;
    }

    /// Returns whether a snapshot is taken at the start of the transaction.
    ///
    /// @return `true` if a snapshot is taken at transaction start
    public boolean getSetSnapshot() {
        return NativeFields.getBoolean(MH_GET_SET_SNAPSHOT, ptr());
    }

    @Override
    protected void tryClose(MemorySegment ptr) throws Throwable {
        MH_DESTROY.invokeExact(ptr);
    }
}
