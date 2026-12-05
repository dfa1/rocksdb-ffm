package io.github.dfa1.rocksdbffm;

import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.lang.invoke.MethodHandle;

/// FFM wrapper for `rocksdb_wal_iterator_t`.
///
/// Iterates over [WriteBatch] entries written to the WAL since a given [SequenceNumber].
/// Useful for change-data-capture, replication, and auditing.
///
/// Always close after use.
///
/// ```
/// SequenceNumber from = db.getLatestSequenceNumber();
/// db.put("k".getBytes(), "v".getBytes());
///
/// try (WalIterator it = db.getUpdatesSince(from)) {
///     for (; it.isValid(); it.next()) {
///         try (WalBatchResult result = it.getBatch()) {
///             // process result.writeBatch()
///         }
///     }
///     it.checkStatus();
/// }
/// ```
public final class WalIterator extends NativeObjectChild {

    /// `void rocksdb_wal_iter_next(rocksdb_wal_iterator_t* iter);`
    private static final MethodHandle MH_NEXT = NativeLibrary.guardedDowncall(
        "rocksdb_wal_iter_next", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS), Receiver.OWN, WalIterator.class
    );
    /// `unsigned char rocksdb_wal_iter_valid(const rocksdb_wal_iterator_t*);`
    private static final MethodHandle MH_VALID = NativeLibrary.guardedDowncall(
        "rocksdb_wal_iter_valid", FunctionDescriptor.of(ValueLayout.JAVA_BYTE, ValueLayout.ADDRESS), Receiver.OWN, WalIterator.class
    );
    /// `void rocksdb_wal_iter_status(const rocksdb_wal_iterator_t* iter, char** errptr);`
    private static final MethodHandle MH_STATUS = NativeLibrary.guardedDowncall(
        "rocksdb_wal_iter_status", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.ADDRESS), Receiver.OWN, WalIterator.class
    );
    /// `rocksdb_writebatch_t* rocksdb_wal_iter_get_batch(const rocksdb_wal_iterator_t* iter, uint64_t* seq);`
    private static final MethodHandle MH_GET_BATCH = NativeLibrary.guardedDowncall(
        "rocksdb_wal_iter_get_batch", FunctionDescriptor.of(ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.ADDRESS), Receiver.OWN, WalIterator.class
    );
    /// `void rocksdb_wal_iter_destroy(const rocksdb_wal_iterator_t* iter);`
    private static final MethodHandle MH_DESTROY = NativeLibrary.downcall(
        "rocksdb_wal_iter_destroy", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS)
    );

    // rocksdb_wal_iter_get_batch is only safe to call once per position: a second call before
    // next() moves the iterator on crashes inside RocksDB's own WriteBatch move-assignment
    // instead of raising a Java exception (see getBatch()'s guard below).
    private boolean batchFetchedAtCurrentPosition;

    /// The calls in flight on this iterator, so a close from another thread (its own, or its database's sweep) waits for
    /// them instead of destroying it under them.
    private final ChildDomain domain;

    private WalIterator(NativeObjectParent owningDb, MemorySegment ptr) {
        super(ptr);
        this.domain = new ChildDomain();
        // The database this iterator reads through; it holds raw pointers into the database's state.
        childOf(owningDb);
    }

    static WalIterator wrap(NativeObjectParent owningDb, MemorySegment ptr) {
        return new WalIterator(owningDb, ptr);
    }

    /// @return the domain the calls on this iterator count in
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

    /// Returns `true` if the iterator is positioned at a valid batch.
    ///
    /// @return `true` if the iterator is valid
    public boolean isValid() {
        try {
            return NativeCalls.fromByte((byte) MH_VALID.invokeExact(this));
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("wal_iter_valid failed", t);
        }
    }

    /// Moves to the next [WriteBatch]. Only call when [#isValid()] is `true`.
    public void next() {
        try {
            MH_NEXT.invokeExact(this);
            batchFetchedAtCurrentPosition = false;
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("wal_iter_next failed", t);
        }
    }

    /// Checks for any error encountered during iteration.
    /// Always call after the iteration loop to detect I/O errors.
    ///
    /// @throws RocksDBException if an error occurred
    public void checkStatus() {
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment err = NativeCalls.errHolder(arena);
            MH_STATUS.invokeExact(this, err);
            NativeCalls.checkError(err);
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("wal_iter_status failed", t);
        }
    }

    /// Returns the current [WriteBatch] and the [SequenceNumber] of its first transaction.
    /// The caller owns the returned [WalBatchResult] and must close it. Only call once per
    /// position — call [#next()] before calling this again.
    ///
    /// @return the current batch and its sequence number
    /// @throws IllegalStateException if [#isValid()] is `false`, or if this is called a second
    ///                                time at the same position without an intervening
    ///                                [#next()] — RocksDB's C API (`rocksdb_wal_iter_get_batch`)
    ///                                is only safe to call once per position; calling it again
    ///                                crashes the JVM (inside `WriteBatch`'s own move-assignment)
    ///                                instead of raising a Java exception
    public WalBatchResult getBatch() {
        if (!isValid()) {
            throw new IllegalStateException("wal iterator is not valid: getBatch() can only be called while isValid() is true");
        }
        if (batchFetchedAtCurrentPosition) {
            throw new IllegalStateException(
                    "getBatch() was already called at this position: call next() before calling it again");
        }
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment seqHolder = arena.allocate(ValueLayout.JAVA_LONG);
            MemorySegment batchPtr = (MemorySegment) MH_GET_BATCH.invokeExact(this, seqHolder);
            long seq = seqHolder.get(ValueLayout.JAVA_LONG, 0);
            batchFetchedAtCurrentPosition = true;
            return new WalBatchResult(SequenceNumber.of(seq), WriteBatch.wrap(batchPtr));
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("wal_iter_get_batch failed", t);
        }
    }

    @Override
    protected void tryClose(MemorySegment ptr) throws Throwable {
        MH_DESTROY.invokeExact(ptr);
    }
}
