package io.github.dfa1.rocksdbffm;

import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.lang.invoke.MethodHandle;
import java.time.Duration;
import java.util.Objects;
import java.util.concurrent.TimeUnit;
import java.time.temporal.ChronoUnit;

/// Options controlling the behavior of [ReadWriteDB#waitForCompact].
///
/// ```
/// try (WaitForCompactOptions opts = WaitForCompactOptions.create()
///         .setFlush(true)
///         .setTimeout(Duration.ofSeconds(30))) {
///     db.waitForCompact(opts);
/// }
/// ```
public final class WaitForCompactOptions extends NativeObject {

    /// `rocksdb_wait_for_compact_options_t* rocksdb_wait_for_compact_options_create(void);`
    private static final MethodHandle MH_CREATE = NativeLibrary.downcall(
        "rocksdb_wait_for_compact_options_create", FunctionDescriptor.of(ValueLayout.ADDRESS)
    );
    /// `void rocksdb_wait_for_compact_options_destroy(rocksdb_wait_for_compact_options_t* opt);`
    private static final MethodHandle MH_DESTROY = NativeLibrary.downcall(
        "rocksdb_wait_for_compact_options_destroy", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS)
    );
    /// `void rocksdb_wait_for_compact_options_set_abort_on_pause(rocksdb_wait_for_compact_options_t* opt, unsigned char v);`
    private static final MethodHandle MH_SET_ABORT_ON_PAUSE = NativeLibrary.downcall(
        "rocksdb_wait_for_compact_options_set_abort_on_pause", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.JAVA_BYTE)
    );
    /// `unsigned char rocksdb_wait_for_compact_options_get_abort_on_pause(rocksdb_wait_for_compact_options_t* opt);`
    private static final MethodHandle MH_GET_ABORT_ON_PAUSE = NativeLibrary.downcall(
        "rocksdb_wait_for_compact_options_get_abort_on_pause", FunctionDescriptor.of(ValueLayout.JAVA_BYTE, ValueLayout.ADDRESS)
    );
    /// `void rocksdb_wait_for_compact_options_set_flush(rocksdb_wait_for_compact_options_t* opt, unsigned char v);`
    private static final MethodHandle MH_SET_FLUSH = NativeLibrary.downcall(
        "rocksdb_wait_for_compact_options_set_flush", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.JAVA_BYTE)
    );
    /// `unsigned char rocksdb_wait_for_compact_options_get_flush(rocksdb_wait_for_compact_options_t* opt);`
    private static final MethodHandle MH_GET_FLUSH = NativeLibrary.downcall(
        "rocksdb_wait_for_compact_options_get_flush", FunctionDescriptor.of(ValueLayout.JAVA_BYTE, ValueLayout.ADDRESS)
    );
    /// `void rocksdb_wait_for_compact_options_set_close_db(rocksdb_wait_for_compact_options_t* opt, unsigned char v);`
    private static final MethodHandle MH_SET_CLOSE_DB = NativeLibrary.downcall(
        "rocksdb_wait_for_compact_options_set_close_db", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.JAVA_BYTE)
    );
    /// `unsigned char rocksdb_wait_for_compact_options_get_close_db(rocksdb_wait_for_compact_options_t* opt);`
    private static final MethodHandle MH_GET_CLOSE_DB = NativeLibrary.downcall(
        "rocksdb_wait_for_compact_options_get_close_db", FunctionDescriptor.of(ValueLayout.JAVA_BYTE, ValueLayout.ADDRESS)
    );
    /// `void rocksdb_wait_for_compact_options_set_timeout(rocksdb_wait_for_compact_options_t* opt, uint64_t microseconds);`
    private static final MethodHandle MH_SET_TIMEOUT = NativeLibrary.downcall(
        "rocksdb_wait_for_compact_options_set_timeout", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.JAVA_LONG)
    );
    /// `uint64_t rocksdb_wait_for_compact_options_get_timeout(rocksdb_wait_for_compact_options_t* opt);`
    private static final MethodHandle MH_GET_TIMEOUT = NativeLibrary.downcall(
        "rocksdb_wait_for_compact_options_get_timeout", FunctionDescriptor.of(ValueLayout.JAVA_LONG, ValueLayout.ADDRESS)
    );

    private WaitForCompactOptions(MemorySegment ptr) {
        super(ptr);
    }

    /// Creates a new [WaitForCompactOptions] with default settings.
    ///
    /// @return a new [WaitForCompactOptions]; caller must close it
    public static WaitForCompactOptions create() {
        try {
            return new WaitForCompactOptions((MemorySegment) MH_CREATE.invokeExact());
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("WaitForCompactOptions create failed", t);
        }
    }

    /// If `true`, [ReadWriteDB#waitForCompact] throws [RocksDBException] when background work
    /// is paused rather than blocking indefinitely.
    /// Default: `false`.
    ///
    /// @param value `true` to abort on pause instead of blocking
    /// @return `this` for chaining
    public WaitForCompactOptions setAbortOnPause(boolean value) {
        NativeFields.setBoolean(MH_SET_ABORT_ON_PAUSE, ptr(), value);
        return this;
    }

    /// Returns `true` if the wait will abort when background work is paused.
    ///
    /// @return `true` if abort-on-pause is enabled
    public boolean isAbortOnPause() {
        return NativeFields.getBoolean(MH_GET_ABORT_ON_PAUSE, ptr());
    }

    /// If `true`, triggers a memtable flush before waiting for compaction.
    /// Default: `false`.
    ///
    /// @param value `true` to flush before waiting
    /// @return `this` for chaining
    public WaitForCompactOptions setFlush(boolean value) {
        NativeFields.setBoolean(MH_SET_FLUSH, ptr(), value);
        return this;
    }

    /// Returns `true` if a memtable flush will be triggered before waiting.
    ///
    /// @return `true` if flush-before-wait is enabled
    public boolean isFlush() {
        return NativeFields.getBoolean(MH_GET_FLUSH, ptr());
    }

    /// If `true`, closes the DB after all compactions finish.
    /// Default: `false`.
    ///
    /// @param value `true` to close the DB once compaction is complete
    /// @return `this` for chaining
    public WaitForCompactOptions setCloseDb(boolean value) {
        NativeFields.setBoolean(MH_SET_CLOSE_DB, ptr(), value);
        return this;
    }

    /// Returns `true` if the DB will be closed after compaction finishes.
    ///
    /// @return `true` if close-after-compact is enabled
    public boolean isCloseDb() {
        return NativeFields.getBoolean(MH_GET_CLOSE_DB, ptr());
    }

    /// Maximum time to wait. [Duration#ZERO] means no timeout.
    /// Default: no timeout.
    ///
    /// @param timeout maximum wait duration; [Duration#ZERO] disables the timeout
    /// @return `this` for chaining
    /// @throws NullPointerException     if `timeout` is `null`
    /// @throws IllegalArgumentException if `timeout` is negative
    public WaitForCompactOptions setTimeout(Duration timeout) {
        Objects.requireNonNull(timeout, "timeout must not be null");
        if (timeout.isNegative()) {
            throw new IllegalArgumentException("timeout must not be negative: " + timeout);
        }
        NativeFields.setLong(MH_SET_TIMEOUT, ptr(), TimeUnit.MICROSECONDS.convert(timeout));
        return this;
    }

    /// Returns the maximum wait duration. [Duration#ZERO] means no timeout.
    ///
    /// @return configured timeout duration
    public Duration getTimeout() {
        return Duration.of(NativeFields.getLong(MH_GET_TIMEOUT, ptr()), ChronoUnit.MICROS);
    }

    @Override
    protected void tryClose(MemorySegment ptr) throws Throwable {
        MH_DESTROY.invokeExact(ptr);
    }
}
