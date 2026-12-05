package io.github.dfa1.rocksdbffm;

import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.lang.invoke.MethodHandle;

/// FFM wrapper for `rocksdb_perfcontext_t`.
///
/// Wraps the **thread-local** RocksDB perf context, which accumulates
/// fine-grained counters and timings for every operation on the calling thread.
///
/// ## Typical usage
///
/// ```
/// PerfContext.setPerfLevel(PerfLevel.ENABLE_COUNT);
///
/// try (PerfContext ctx = PerfContext.newPerfContext()) {
///     db.get("key".getBytes());
///
///     long blockCacheHits = ctx.metric(PerfMetric.BLOCK_CACHE_HIT_COUNT);
///     long blockReads     = ctx.metric(PerfMetric.BLOCK_READ_COUNT);
///     System.out.println(ctx.report(true));
/// }
///
/// PerfContext.setPerfLevel(PerfLevel.DISABLE);
/// ```
///
/// ## Thread-locality
///
/// The perf context is thread-local: [#newPerfContext()] wraps the context of the
/// calling thread. Metrics accumulated on one thread are invisible to others.
/// Always create, use, and close [PerfContext] on the same thread: reading or resetting it from another
/// thread throws [WrongThreadException].
///
/// **Virtual threads:** a virtual thread may move to a different carrier thread between two calls, and
/// RocksDB's context belongs to the carrier, not the virtual thread, so the counters can then be another
/// thread's. Measure from a platform thread, or keep the virtual thread pinned (for example inside a
/// `synchronized` block) for the whole measurement window.
///
/// ## Overhead
///
/// Every thread starts at [PerfLevel#ENABLE_COUNT] (RocksDB's default): counters only, no timing.
/// The timing levels add clock reads to every operation; enable them only around the code under
/// measurement.
public final class PerfContext extends NativeObject {

    /// `void rocksdb_set_perf_level(int);`
    private static final MethodHandle MH_SET_PERF_LEVEL = NativeLibrary.downcall(
        "rocksdb_set_perf_level", FunctionDescriptor.ofVoid(ValueLayout.JAVA_INT)
    );
    /// `rocksdb_perfcontext_t* rocksdb_perfcontext_create(void);`
    private static final MethodHandle MH_CREATE = NativeLibrary.downcall(
        "rocksdb_perfcontext_create", FunctionDescriptor.of(ValueLayout.ADDRESS)
    );
    /// `void rocksdb_perfcontext_reset(rocksdb_perfcontext_t* context);`
    private static final MethodHandle MH_RESET = NativeLibrary.downcall(
        "rocksdb_perfcontext_reset", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS)
    );
    /// `char* rocksdb_perfcontext_report(rocksdb_perfcontext_t* context, unsigned char exclude_zero_counters);`
    private static final MethodHandle MH_REPORT = NativeLibrary.downcall(
        "rocksdb_perfcontext_report",
        FunctionDescriptor.of(ValueLayout.ADDRESS,
            ValueLayout.ADDRESS,   // context
            ValueLayout.JAVA_BYTE) // exclude_zero_counters
    );
    /// `uint64_t rocksdb_perfcontext_metric(rocksdb_perfcontext_t* context, int metric);`
    private static final MethodHandle MH_METRIC = NativeLibrary.downcall(
        "rocksdb_perfcontext_metric",
        FunctionDescriptor.of(ValueLayout.JAVA_LONG,
            ValueLayout.ADDRESS,  // context
            ValueLayout.JAVA_INT) // metric
    );
    /// `void rocksdb_perfcontext_destroy(rocksdb_perfcontext_t* context);`
    private static final MethodHandle MH_DESTROY = NativeLibrary.downcall(
        "rocksdb_perfcontext_destroy", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS)
    );

    /// The thread whose perf context this wraps; the native object is a view of that thread's `thread_local`.
    private final Thread owner;

    private PerfContext(MemorySegment ptr) {
        super(ptr);
        this.owner = Thread.currentThread();
    }

    /// Returns [#ptr()] for a call that reads or resets the counters.
    ///
    /// @return the native pointer
    /// @throws WrongThreadException if called from a thread other than the one that created this object
    private MemorySegment ownedPtr() {
        if (Thread.currentThread() != owner) {
            throw new WrongThreadException("PerfContext belongs to " + owner + ": its counters are thread-local");
        }
        return ptr();
    }

    // -----------------------------------------------------------------------
    // Global level control
    // -----------------------------------------------------------------------

    /// Sets the instrumentation level for the calling thread.
    ///
    /// Must be called before creating or using a [PerfContext] to have effect.
    /// Always reset to [PerfLevel#DISABLE] when measurement is complete.
    ///
    /// @param level the desired instrumentation level
    public static void setPerfLevel(PerfLevel level) {
        try {
            MH_SET_PERF_LEVEL.invokeExact(level.value);
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("setPerfLevel failed", t);
        }
    }

    // -----------------------------------------------------------------------
    // Factory
    // -----------------------------------------------------------------------

    /// Wraps the calling thread's perf context and resets all counters to zero.
    ///
    /// Use this as the standard entry point when you want a clean measurement window.
    ///
    /// @return a [PerfContext] for the calling thread with all counters reset
    public static PerfContext newPerfContext() {
        PerfContext ctx = currentPerfContext();
        ctx.reset();
        return ctx;
    }

    /// Wraps the calling thread's perf context without resetting counters.
    ///
    /// Use this when you want to observe metrics that have already accumulated,
    /// or when you manage [#reset()] yourself.
    ///
    /// @return a [PerfContext] wrapping the calling thread's current counters
    public static PerfContext currentPerfContext() {
        try {
            return new PerfContext((MemorySegment) MH_CREATE.invokeExact());
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("PerfContext.currentPerfContext failed", t);
        }
    }

    // -----------------------------------------------------------------------
    // Operations
    // -----------------------------------------------------------------------

    /// Resets all counters and timers to zero on the calling thread.
    public void reset() {
        try {
            MH_RESET.invokeExact(ownedPtr());
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("reset failed", t);
        }
    }

    /// Returns the accumulated value for the given metric since the last [#reset()].
    ///
    /// @param metric the metric to read
    /// @return accumulated value for the metric
    public long metric(PerfMetric metric) {
        try {
            return (long) MH_METRIC.invokeExact(ownedPtr(), metric.value);
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("metric failed", t);
        }
    }

    /// Returns a human-readable report of all metrics.
    ///
    /// @param excludeZeroCounters if `true`, metrics with a zero value are omitted
    /// @return formatted report string
    public String report(boolean excludeZeroCounters) {
        MemorySegment strPtr;
        try {
            strPtr = (MemorySegment) MH_REPORT.invokeExact(ownedPtr(),
                    NativeCalls.toByte(excludeZeroCounters));
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("report failed", t);
        }
        if (MemorySegment.NULL.equals(strPtr)) {
            return "";
        }
        return NativeCalls.toJavaString(strPtr);
    }

    @Override
    protected void tryClose(MemorySegment ptr) throws Throwable {
        MH_DESTROY.invokeExact(ptr);
    }
}
