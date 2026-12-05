package io.github.dfa1.rocksdbffm;

import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.lang.invoke.MethodHandle;
import java.nio.file.Path;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

/// FFM wrapper for `rocksdb_replayer_t`.
///
/// Replays a trace file captured via [RocksDBTracingOperations#startTrace] against a target
/// database, reissuing each recorded operation in order, subject to
/// [ReplayOptions#setFastForward] timing and [ReplayOptions#setNumThreads] concurrency.
/// Typically opened against a *different* database than the one that produced the trace --
/// e.g. replaying captured production traffic against a candidate build to validate a change
/// before rollout.
///
/// ```
/// try (Options dbOpts = Options.newOptions().setCreateIfMissing(true); var db = RocksDB.openReadWrite(candidatePath, dbOpts);
///      var replayer = Replayer.create(db, tracePath)) {
///     replayer.prepare();
///     replayer.replay(ReplayOptions.newReplayOptions());
/// }
/// ```
public final class Replayer extends NativeObjectChild {

    /// `rocksdb_replayer_t* rocksdb_new_default_replayer(rocksdb_t* db, rocksdb_column_family_handle_t** column_families, size_t num_column_families, rocksdb_env_t* env, const rocksdb_envoptions_t* env_options, const char* trace_path, char** errptr);`
    private static final MethodHandle MH_CREATE = NativeLibrary.downcall(
        "rocksdb_new_default_replayer",
        FunctionDescriptor.of(ValueLayout.ADDRESS,
            ValueLayout.ADDRESS,   // db
            ValueLayout.ADDRESS,   // column_families
            NativeCalls.SIZE_T,    // num_column_families
            ValueLayout.ADDRESS,   // env
            ValueLayout.ADDRESS,   // env_options
            ValueLayout.ADDRESS,   // trace_path
            ValueLayout.ADDRESS) // errptr
    );
    /// `void rocksdb_replayer_prepare(rocksdb_replayer_t*, char** errptr);`
    private static final MethodHandle MH_PREPARE = NativeLibrary.downcall(
        "rocksdb_replayer_prepare", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.ADDRESS)
    );
    /// `uint64_t rocksdb_replayer_get_header_timestamp(const rocksdb_replayer_t*);`
    private static final MethodHandle MH_GET_HEADER_TIMESTAMP = NativeLibrary.downcall(
        "rocksdb_replayer_get_header_timestamp", FunctionDescriptor.of(ValueLayout.JAVA_LONG, ValueLayout.ADDRESS)
    );
    /// `void rocksdb_replayer_replay(rocksdb_replayer_t*, const rocksdb_replay_options_t*, char** errptr);`
    private static final MethodHandle MH_REPLAY = NativeLibrary.downcall(
        "rocksdb_replayer_replay", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.ADDRESS)
    );
    /// `void rocksdb_replayer_destroy(rocksdb_replayer_t*);`
    private static final MethodHandle MH_DESTROY = NativeLibrary.downcall(
        "rocksdb_replayer_destroy", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS)
    );

    /// The column families this replayer replays into. The native replayer keeps raw pointers to their handles, which
    /// [NativeDB#removeColumnFamily(ColumnFamilyHandle)] frees when one is dropped.
    private final List<ColumnFamilyHandle> columnFamilies;

    /// The calls in flight on this replayer, so a close from another thread (its own, or its database's sweep) waits for
    /// a replay instead of destroying the replayer under it.
    private final ChildDomain domain;

    private Replayer(NativeObjectParent owningDb, List<ColumnFamilyHandle> columnFamilies, MemorySegment ptr) {
        super(ptr);
        this.domain = new ChildDomain();
        this.columnFamilies = columnFamilies;
        // The database trace records are replayed into; the replayer keeps raw pointers to it.
        childOf(owningDb);
    }

    /// @return the domain the calls on this replayer count in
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

    /// Returns [#ptr()] for a call that replays into the column families, after checking that none was dropped.
    ///
    /// @return the native replayer pointer
    /// @throws IllegalStateException if this replayer is closed or one of its column families was dropped
    private MemorySegment openPtr() {
        MemorySegment ptr = ptr();
        for (ColumnFamilyHandle cf : columnFamilies) {
            cf.ptr();
        }
        return ptr;
    }

    /// Opens `tracePath` for replay against `db`'s default column family, using the default
    /// [Env] (`Env::Default()`) and default [EnvOptions] to open the trace file.
    ///
    /// @param db        target database to replay operations against
    /// @param tracePath trace file previously written by [RocksDBTracingOperations#startTrace]
    /// @return a new [Replayer]; caller must close it
    public static Replayer create(RocksDBWriteOperations db, Path tracePath) {
        return create(db, tracePath, List.of(), Env.DEFAULTS, EnvOptions.DEFAULTS);
    }

    /// [#create(RocksDBWriteOperations, Path)] against specific column families, with an
    /// explicit [Env]/[EnvOptions] pair (e.g. [Env#memEnv()] in tests). The env/envOptions pair
    /// remains owned by the caller -- RocksDB only reads it while opening the trace file. The
    /// replayer does keep raw pointers to the `cfs` handles: dropping one of them makes
    /// [#prepare()] and [#replay(ReplayOptions)] throw [IllegalStateException].
    ///
    /// @param db         target database to replay operations against
    /// @param tracePath  trace file previously written by [RocksDBTracingOperations#startTrace]
    /// @param cfs        column families to replay against; empty means the default column
    ///                   family only
    /// @param env        environment used to open the trace file
    /// @param envOptions file-I/O tuning for reading the trace file
    /// @return a new [Replayer]; caller must close it
    public static Replayer create(RocksDBWriteOperations db, Path tracePath, List<ColumnFamilyHandle> cfs, Env env,
            EnvOptions envOptions) {
        // Explicit section, not a guarded handle: it spans the replayer's registration as a child, so a close cannot sweep
        // the children between the downcall and the registration and leak it.
        NativeDB guard = (NativeDB) db;
        int token = guard.enter();
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment err = NativeCalls.errHolder(arena);
            MemorySegment cfArr = arena.allocate(ValueLayout.ADDRESS, cfs.size());
            for (int i = 0; i < cfs.size(); i++) {
                cfArr.setAtIndex(ValueLayout.ADDRESS, i, cfs.get(i).ptr());
            }
            MemorySegment pathSeg = arena.allocateFrom(tracePath.toString());
            MemorySegment ptr = (MemorySegment) MH_CREATE.invokeExact(
                    guard.dbPtr(), cfArr, (long) cfs.size(), env.ptr(), envOptions.ptr(), pathSeg, err);
            NativeCalls.checkError(err);
            return new Replayer(guard, List.copyOf(cfs), ptr);
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("Replayer.create failed", t);
        } finally {
            guard.exit(token);
        }
    }

    /// Reads and validates the trace file's header. Must be called once, before the first
    /// [#replay(ReplayOptions)].
    ///
    /// @throws IllegalStateException if this replayer is closed or one of its column families was dropped
    public void prepare() {
        // Explicit section, not a guarded handle: openPtr() must check the column families inside it, and they are a list.
        int token = domain.enter();
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment err = NativeCalls.errHolder(arena);
            MH_PREPARE.invokeExact(openPtr(), err);
            NativeCalls.checkError(err);
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("prepare failed", t);
        } finally {
            domain.exit(token);
        }
    }

    /// Returns the timestamp recorded in the trace file's header -- when the original
    /// [RocksDBTracingOperations#startTrace] capture began.
    ///
    /// @return capture start time
    public Instant getHeaderTimestamp() {
        // Explicit section: NativeFields reads the pointer it is given, so it must be read inside a section.
        int token = domain.enter();
        try {
            long micros = NativeFields.getLong(MH_GET_HEADER_TIMESTAMP, ptr());
            return Instant.EPOCH.plus(micros, ChronoUnit.MICROS);
        } finally {
            domain.exit(token);
        }
    }

    /// Reissues every operation recorded in the trace file against the target database,
    /// according to `options`. Blocks until replay completes.
    ///
    /// @param options concurrency and timing controls for playback
    /// @throws IllegalStateException if this replayer is closed or one of its column families was dropped
    public void replay(ReplayOptions options) {
        // Explicit section, not a guarded handle: openPtr() must check the column families inside it, and they are a list.
        int token = domain.enter();
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment err = NativeCalls.errHolder(arena);
            MH_REPLAY.invokeExact(openPtr(), options.ptr(), err);
            NativeCalls.checkError(err);
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("replay failed", t);
        } finally {
            domain.exit(token);
        }
    }

    @Override
    protected void tryClose(MemorySegment ptr) throws Throwable {
        MH_DESTROY.invokeExact(ptr);
    }
}
