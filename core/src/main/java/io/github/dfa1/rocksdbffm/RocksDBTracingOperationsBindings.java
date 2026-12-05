package io.github.dfa1.rocksdbffm;

import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.lang.invoke.MethodHandle;
import java.nio.file.Path;

/// FFM plumbing for [RocksDBTracingOperations]'s default methods -- kept out of [RocksDB] itself
/// so that class doesn't also have to hold every feature area's `MH_` fields. Not an
/// `interface`-nested holder: interface fields are implicitly `public static final`, so a
/// `private static final MethodHandle` (required by AGENTS.md) cannot live directly on
/// `RocksDBTracingOperations` -- this package-private top-level class is the closest equivalent.
/// Named after the interface it backs, `<InterfaceName>Bindings`, so the pairing stays obvious
/// as more capability interfaces (`RocksDBReadOperations`, ...) get the same treatment.
final class RocksDBTracingOperationsBindings {

    /// `void rocksdb_start_trace(rocksdb_t* db, rocksdb_env_t* env, const rocksdb_envoptions_t* env_options, const rocksdb_trace_options_t* options, const char* trace_path, char** errptr);`
    private static final MethodHandle MH_START_TRACE = NativeLibrary.guardedDowncall(
        "rocksdb_start_trace",
        FunctionDescriptor.ofVoid(
            ValueLayout.ADDRESS,  // db
            ValueLayout.ADDRESS,  // env
            ValueLayout.ADDRESS,  // env_options
            ValueLayout.ADDRESS,  // options
            ValueLayout.ADDRESS,  // trace_path
            ValueLayout.ADDRESS),  // errptr
        Receiver.BASE_DB, NativeDB.class, Env.class, EnvOptions.class, TraceOptions.class
    );
    /// `void rocksdb_end_trace(rocksdb_t* db, char** errptr);`
    private static final MethodHandle MH_END_TRACE = NativeLibrary.guardedDowncall(
        "rocksdb_end_trace", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.ADDRESS), Receiver.BASE_DB, NativeDB.class
    );
    /// `void rocksdb_start_io_trace(rocksdb_t* db, rocksdb_env_t* env, const rocksdb_envoptions_t* env_options, const rocksdb_trace_options_t* options, const char* trace_path, char** errptr);`
    private static final MethodHandle MH_START_IO_TRACE = NativeLibrary.guardedDowncall(
        "rocksdb_start_io_trace",
        FunctionDescriptor.ofVoid(
            ValueLayout.ADDRESS,  // db
            ValueLayout.ADDRESS,  // env
            ValueLayout.ADDRESS,  // env_options
            ValueLayout.ADDRESS,  // options
            ValueLayout.ADDRESS,  // trace_path
            ValueLayout.ADDRESS),  // errptr
        Receiver.BASE_DB, NativeDB.class, Env.class, EnvOptions.class, TraceOptions.class
    );
    /// `void rocksdb_end_io_trace(rocksdb_t* db, char** errptr);`
    private static final MethodHandle MH_END_IO_TRACE = NativeLibrary.guardedDowncall(
        "rocksdb_end_io_trace", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.ADDRESS), Receiver.BASE_DB, NativeDB.class
    );
    /// `void rocksdb_start_block_cache_trace(rocksdb_t* db, rocksdb_env_t* env, const rocksdb_envoptions_t* env_options, const rocksdb_trace_options_t* options, const char* trace_path, char** errptr);`
    private static final MethodHandle MH_START_BLOCK_CACHE_TRACE = NativeLibrary.guardedDowncall(
        "rocksdb_start_block_cache_trace",
        FunctionDescriptor.ofVoid(
            ValueLayout.ADDRESS,  // db
            ValueLayout.ADDRESS,  // env
            ValueLayout.ADDRESS,  // env_options
            ValueLayout.ADDRESS,  // options
            ValueLayout.ADDRESS,  // trace_path
            ValueLayout.ADDRESS),  // errptr
        Receiver.BASE_DB, NativeDB.class, Env.class, EnvOptions.class, TraceOptions.class
    );
    /// `void rocksdb_start_block_cache_trace_with_options(rocksdb_t* db, rocksdb_env_t* env, const rocksdb_envoptions_t* env_options, const rocksdb_block_cache_trace_options_t* options, const rocksdb_block_cache_trace_writer_options_t* writer_options, const char* trace_path, char** errptr);`
    private static final MethodHandle MH_START_BLOCK_CACHE_TRACE_WITH_OPTIONS = NativeLibrary.guardedDowncall(
        "rocksdb_start_block_cache_trace_with_options",
        FunctionDescriptor.ofVoid(
            ValueLayout.ADDRESS,  // db
            ValueLayout.ADDRESS,  // env
            ValueLayout.ADDRESS,  // env_options
            ValueLayout.ADDRESS,  // options
            ValueLayout.ADDRESS,  // writer_options
            ValueLayout.ADDRESS,  // trace_path
            ValueLayout.ADDRESS),  // errptr
        Receiver.BASE_DB, NativeDB.class, Env.class, EnvOptions.class, BlockCacheTraceOptions.class, BlockCacheTraceWriterOptions.class
    );
    /// `void rocksdb_end_block_cache_trace(rocksdb_t* db, char** errptr);`
    private static final MethodHandle MH_END_BLOCK_CACHE_TRACE = NativeLibrary.guardedDowncall(
        "rocksdb_end_block_cache_trace", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.ADDRESS), Receiver.BASE_DB, NativeDB.class
    );

    private RocksDBTracingOperationsBindings() {
    }

    /// [#startTrace(RocksDBTracingOperations, Path, Env, EnvOptions, TraceOptions)] using the
    /// immortal default [Env]/[EnvOptions] pair.
    static void startTrace(RocksDBTracingOperations db, Path tracePath, TraceOptions traceOptions) {
        startTrace(db, tracePath, Env.DEFAULTS, EnvOptions.DEFAULTS, traceOptions);
    }

    static void startTrace(RocksDBTracingOperations db,
            Path tracePath,
            Env env,
            EnvOptions envOptions,
            TraceOptions traceOptions) {
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment err = NativeCalls.errHolder(arena);
            MemorySegment pathSeg = arena.allocateFrom(tracePath.toString());
            MH_START_TRACE.invokeExact((NativeDB) db, env, envOptions, traceOptions, pathSeg, err);
            NativeCalls.checkError(err);
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("startTrace failed", t);
        }
    }

    static void endTrace(RocksDBTracingOperations db) {
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment err = NativeCalls.errHolder(arena);
            MH_END_TRACE.invokeExact((NativeDB) db, err);
            NativeCalls.checkError(err);
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("endTrace failed", t);
        }
    }

    /// [#startIoTrace(RocksDBTracingOperations, Path, Env, EnvOptions, TraceOptions)] using the
    /// immortal default [Env]/[EnvOptions] pair.
    static void startIoTrace(RocksDBTracingOperations db, Path tracePath, TraceOptions traceOptions) {
        startIoTrace(db, tracePath, Env.DEFAULTS, EnvOptions.DEFAULTS, traceOptions);
    }

    static void startIoTrace(RocksDBTracingOperations db,
            Path tracePath,
            Env env,
            EnvOptions envOptions,
            TraceOptions traceOptions) {
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment err = NativeCalls.errHolder(arena);
            MemorySegment pathSeg = arena.allocateFrom(tracePath.toString());
            MH_START_IO_TRACE.invokeExact((NativeDB) db, env, envOptions, traceOptions, pathSeg, err);
            NativeCalls.checkError(err);
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("startIoTrace failed", t);
        }
    }

    static void endIoTrace(RocksDBTracingOperations db) {
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment err = NativeCalls.errHolder(arena);
            MH_END_IO_TRACE.invokeExact((NativeDB) db, err);
            NativeCalls.checkError(err);
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("endIoTrace failed", t);
        }
    }

    /// [#startBlockCacheTrace(RocksDBTracingOperations, Path, Env, EnvOptions, TraceOptions)]
    /// using the immortal default [Env]/[EnvOptions] pair.
    static void startBlockCacheTrace(RocksDBTracingOperations db, Path tracePath, TraceOptions traceOptions) {
        startBlockCacheTrace(db, tracePath, Env.DEFAULTS, EnvOptions.DEFAULTS, traceOptions);
    }

    static void startBlockCacheTrace(RocksDBTracingOperations db,
            Path tracePath,
            Env env,
            EnvOptions envOptions,
            TraceOptions traceOptions) {
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment err = NativeCalls.errHolder(arena);
            MemorySegment pathSeg = arena.allocateFrom(tracePath.toString());
            MH_START_BLOCK_CACHE_TRACE.invokeExact((NativeDB) db, env, envOptions, traceOptions,
                    pathSeg, err);
            NativeCalls.checkError(err);
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("startBlockCacheTrace failed", t);
        }
    }

    /// [#startBlockCacheTrace(RocksDBTracingOperations, Path, Env, EnvOptions, BlockCacheTraceOptions,
    /// BlockCacheTraceWriterOptions)] using the immortal default [Env]/[EnvOptions] pair.
    static void startBlockCacheTrace(RocksDBTracingOperations db,
            Path tracePath,
            BlockCacheTraceOptions traceOptions,
            BlockCacheTraceWriterOptions writerOptions) {
        startBlockCacheTrace(db, tracePath, Env.DEFAULTS, EnvOptions.DEFAULTS, traceOptions, writerOptions);
    }

    static void startBlockCacheTrace(RocksDBTracingOperations db,
            Path tracePath,
            Env env,
            EnvOptions envOptions,
            BlockCacheTraceOptions traceOptions,
            BlockCacheTraceWriterOptions writerOptions) {
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment err = NativeCalls.errHolder(arena);
            MemorySegment pathSeg = arena.allocateFrom(tracePath.toString());
            MH_START_BLOCK_CACHE_TRACE_WITH_OPTIONS.invokeExact((NativeDB) db, env, envOptions, traceOptions, writerOptions, pathSeg, err);
            NativeCalls.checkError(err);
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("startBlockCacheTrace failed", t);
        }
    }

    static void endBlockCacheTrace(RocksDBTracingOperations db) {
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment err = NativeCalls.errHolder(arena);
            MH_END_BLOCK_CACHE_TRACE.invokeExact((NativeDB) db, err);
            NativeCalls.checkError(err);
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("endBlockCacheTrace failed", t);
        }
    }
}
