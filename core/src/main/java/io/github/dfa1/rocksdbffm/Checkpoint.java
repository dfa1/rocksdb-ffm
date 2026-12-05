package io.github.dfa1.rocksdbffm;

import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.lang.invoke.MethodHandle;
import java.nio.file.Path;

/// FFM wrapper for `rocksdb_checkpoint_t`.
///
/// A checkpoint is a consistent, point-in-time snapshot of the database
/// written to a new directory. The resulting directory is a valid RocksDB
/// database that can be opened read-only without any recovery.
///
/// ```
/// try (Options dbOpts = Options.newOptions().setCreateIfMissing(true); var db = RocksDB.openReadWrite(dir, dbOpts);
///      var cp = Checkpoint.newCheckpoint(db)) {
///     cp.exportTo(checkpointDir1);
///     db.put("k".getBytes(), "v2".getBytes());
///     cp.exportTo(checkpointDir2);  // second checkpoint, later state
/// }
/// // Each checkpoint directory is an independent read-only database
/// try (var snap = RocksDB.openReadOnly(checkpointDir1)) {
///     snap.get("k".getBytes()); // returns value at checkpoint time
/// }
/// ```
public final class Checkpoint extends NativeObjectChild {

    /// `rocksdb_checkpoint_t* rocksdb_checkpoint_object_create(rocksdb_t* db, char** errptr);`
    private static final MethodHandle MH_CREATE = NativeLibrary.downcall(
        "rocksdb_checkpoint_object_create",
        FunctionDescriptor.of(ValueLayout.ADDRESS,
            ValueLayout.ADDRESS,   // db
            ValueLayout.ADDRESS) // errptr
    );
    /// `void rocksdb_checkpoint_create(rocksdb_checkpoint_t* checkpoint, const char* checkpoint_dir, uint64_t log_size_for_flush, char** errptr);`
    private static final MethodHandle MH_EXPORT = NativeLibrary.guardedDowncall(
        "rocksdb_checkpoint_create",
        FunctionDescriptor.ofVoid(
            ValueLayout.ADDRESS,   // checkpoint
            ValueLayout.ADDRESS,   // checkpoint_dir
            ValueLayout.JAVA_LONG, // log_size_for_flush
            ValueLayout.ADDRESS),  // errptr
        Receiver.OWN, Checkpoint.class
    );
    /// `void rocksdb_checkpoint_object_destroy(rocksdb_checkpoint_t* checkpoint);`
    private static final MethodHandle MH_DESTROY = NativeLibrary.downcall(
        "rocksdb_checkpoint_object_destroy", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS)
    );

    /// The calls in flight on this checkpoint object, so a close from another thread (its own, or its database's sweep)
    /// waits for an export instead of destroying the object under it.
    private final ChildDomain domain;

    private Checkpoint(NativeObjectParent owningDb, MemorySegment ptr) {
        super(ptr);
        this.domain = new ChildDomain();
        // The database this checkpoint object keeps a raw pointer to.
        childOf(owningDb);
    }

    /// Creates a checkpoint object bound to `db`.
    /// The checkpoint object may be reused to export multiple snapshots.
    /// Close it when done — this does not affect the database or any exported checkpoints.
    ///
    /// Accepts any direct-DB type — [ReadWriteDB], [TtlDB], [ReadOnlyDB],
    /// [SecondaryDB], and [OptimisticTransactionDB] all implement [RocksDBReadOperations].
    /// A read-only or secondary handle works too: the native checkpoint call tolerates
    /// `DisableFileDeletions` reporting "not supported" for those and proceeds anyway.
    ///
    /// @param db the database to checkpoint
    /// @return a new [Checkpoint] bound to `db`; caller must close it
    public static Checkpoint newCheckpoint(RocksDBReadOperations db) {
        // Explicit section, not a guarded handle: it spans the checkpoint's registration as a child, so a close cannot sweep
        // the children between the downcall and the registration and leak it.
        NativeDB guard = (NativeDB) db;
        int token = guard.enter();
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment err = NativeCalls.errHolder(arena);
            var ptr = (MemorySegment) MH_CREATE.invokeExact(guard.dbPtr(), err);
            NativeCalls.checkError(err);
            return new Checkpoint(guard, ptr);
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("newCheckpoint failed", t);
        } finally {
            guard.exit(token);
        }
    }

    /// @return the domain the calls on this checkpoint object count in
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

    /// Exports a consistent snapshot of the database to `checkpointDir`.
    /// The directory must not exist yet — RocksDB creates it.
    ///
    /// The exported directory is a fully valid RocksDB database. Open it with
    /// [RocksDB#openReadOnly(Path)] for read-only access.
    ///
    /// @param checkpointDir   target directory (must not exist)
    /// @param logSizeForFlush if the WAL is larger than this threshold,
    ///                        it is flushed to SST files before the checkpoint is taken.
    ///                        Pass [MemorySize#ZERO] to always flush; pass
    ///                        `MemorySize.ofBytes(Long.MAX_VALUE)` to never flush (use WAL as-is).
    public void exportTo(Path checkpointDir, MemorySize logSizeForFlush) {
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment err = NativeCalls.errHolder(arena);
            var dirSeg = arena.allocateFrom(checkpointDir.toString());
            MH_EXPORT.invokeExact(this, dirSeg, logSizeForFlush.toBytes(), err);
            NativeCalls.checkError(err);
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("checkpoint exportTo failed", t);
        }
    }

    /// Exports a consistent snapshot to `checkpointDir`, flushing the WAL
    /// first (equivalent to `exportTo(dir, MemorySize.ZERO)`).
    ///
    /// @param checkpointDir target directory (must not exist)
    public void exportTo(Path checkpointDir) {
        exportTo(checkpointDir, MemorySize.ZERO);
    }

    @Override
    public void tryClose(MemorySegment ptr) throws Throwable {
        MH_DESTROY.invokeExact(ptr);
    }
}
