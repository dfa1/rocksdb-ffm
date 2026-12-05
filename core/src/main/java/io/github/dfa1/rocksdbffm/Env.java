package io.github.dfa1.rocksdbffm;

import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.lang.invoke.MethodHandle;

/// FFM wrapper for `rocksdb_env_t`.
///
/// An Env encapsulates system interactions (file I/O, threading, time).
/// Required to create an [SstFileManager].
///
/// **Lifetime:** [Options#setEnv(Env)], [BackupEngineOptions#setEnv(Env)], [BackupEngine], tracing and
/// [Replayer] keep a raw pointer to their [Env] that outlives the objects they were given it through, so an
/// [Env] must never be freed while one could still use it. The default environment's singleton is never freed
/// by `close()`, and [#memEnv()] is immortal, so using either is safe.
///
/// ```
/// try (Env env = Env.defaultEnv();
///      SstFileManager sfm = SstFileManager.create(env)) {
///     ...
/// }
/// ```
public final class Env extends NativeObject {

    /// `rocksdb_env_t* rocksdb_create_default_env(void);`
    private static final MethodHandle MH_CREATE_DEFAULT = NativeLibrary.downcall(
        "rocksdb_create_default_env", FunctionDescriptor.of(ValueLayout.ADDRESS)
    );
    /// `rocksdb_env_t* rocksdb_create_mem_env(void);`
    private static final MethodHandle MH_CREATE_MEM = NativeLibrary.downcall(
        "rocksdb_create_mem_env", FunctionDescriptor.of(ValueLayout.ADDRESS)
    );
    /// `void rocksdb_env_destroy(rocksdb_env_t*);`
    private static final MethodHandle MH_DESTROY = NativeLibrary.downcall(
        "rocksdb_env_destroy", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS)
    );
    /// `void rocksdb_env_set_background_threads(rocksdb_env_t* env, int n);`
    private static final MethodHandle MH_SET_BACKGROUND_THREADS = NativeLibrary.downcall(
        "rocksdb_env_set_background_threads", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.JAVA_INT)
    );
    /// `int rocksdb_env_get_background_threads(rocksdb_env_t* env);`
    private static final MethodHandle MH_GET_BACKGROUND_THREADS = NativeLibrary.downcall(
        "rocksdb_env_get_background_threads", FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.ADDRESS)
    );
    /// `void rocksdb_env_set_high_priority_background_threads(rocksdb_env_t* env, int n);`
    private static final MethodHandle MH_SET_HIGH_PRIORITY_BACKGROUND_THREADS = NativeLibrary.downcall(
        "rocksdb_env_set_high_priority_background_threads", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.JAVA_INT)
    );
    /// `int rocksdb_env_get_high_priority_background_threads(rocksdb_env_t* env);`
    private static final MethodHandle MH_GET_HIGH_PRIORITY_BACKGROUND_THREADS = NativeLibrary.downcall(
        "rocksdb_env_get_high_priority_background_threads", FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.ADDRESS)
    );

    /// Wrapper around `Env::Default()` for the tracing/[Replayer] overloads that take no [Env]; immortal per
    /// [NativeObject#makeImmortal()]: never closed, and `close()` on it is a no-op.
    static final Env DEFAULTS = defaultEnv().makeImmortal();

    private Env(MemorySegment ptr) {
        super(ptr);
    }

    /// Creates a wrapper around the POSIX default environment.
    ///
    /// The underlying `Env::Default()` singleton is never deleted, but the
    /// wrapper object returned here must be closed when no longer needed.
    ///
    /// @return a new [Env] wrapping the default environment; caller must close it
    public static Env defaultEnv() {
        try {
            return new Env((MemorySegment) MH_CREATE_DEFAULT.invokeExact());
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("Env.defaultEnv failed", t);
        }
    }

    /// Creates an in-memory environment useful for testing.
    ///
    /// Immortal: `close()` does nothing and the environment, with every file stored in it, lives for the whole JVM.
    /// Options, backup engines, traces and databases keep a raw pointer to their environment, and the
    /// environment of a database outlives the options it was opened with, so there is no point at which freeing
    /// it would be safe. Create it once and reuse it; each call leaks the data of everything stored in it.
    ///
    /// @return a new in-memory [Env], valid for the life of the JVM
    public static Env memEnv() {
        try {
            Env env = new Env((MemorySegment) MH_CREATE_MEM.invokeExact());
            env.makeImmortal();
            return env;
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("Env.memEnv failed", t);
        }
    }

    /// Sets the number of low-priority background threads for this env.
    ///
    /// @param n number of low-priority background threads
    /// @return `this` for chaining
    public Env setBackgroundThreads(int n) {
        NativeFields.setInt(MH_SET_BACKGROUND_THREADS, ptr(), n);
        return this;
    }

    /// Returns the number of low-priority background threads.
    ///
    /// @return current low-priority thread count
    public int getBackgroundThreads() {
        return NativeFields.getInt(MH_GET_BACKGROUND_THREADS, ptr());
    }

    /// Sets the number of high-priority background threads (used for compaction).
    ///
    /// @param n number of high-priority background threads
    /// @return `this` for chaining
    public Env setHighPriorityBackgroundThreads(int n) {
        NativeFields.setInt(MH_SET_HIGH_PRIORITY_BACKGROUND_THREADS, ptr(), n);
        return this;
    }

    /// Returns the number of high-priority background threads.
    ///
    /// @return current high-priority thread count
    public int getHighPriorityBackgroundThreads() {
        return NativeFields.getInt(MH_GET_HIGH_PRIORITY_BACKGROUND_THREADS, ptr());
    }

    @Override
    protected void tryClose(MemorySegment ptr) throws Throwable {
        MH_DESTROY.invokeExact(ptr);
    }
}
