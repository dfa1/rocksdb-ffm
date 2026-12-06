package io.github.dfa1.rocksdbffm;

import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.lang.invoke.MethodHandle;
import java.time.Duration;
import java.util.Objects;
import java.util.concurrent.TimeUnit;

/// FFM wrapper for `rocksdb_ratelimiter_t`.
///
/// Controls the rate of I/O issued by RocksDB (compaction, flush, etc.).
///
/// ```
/// try (var limiter = RateLimiter.create(MemorySize.ofMB(100));
///      var opts = Options.newOptions()
///          .setCreateIfMissing(true)
///          .setRateLimiter(limiter)) {
///     var db = RocksDB.openReadWrite(path, opts);
/// }
/// ```
///
/// The rate limiter uses shared ownership: passing it to [Options#setRateLimiter]
/// does not transfer ownership — both objects may be closed independently.
public final class RateLimiter extends NativeObject {

    /// Controls which I/O types are rate-limited.
    public enum Mode {
        /// Rate-limit reads only.
        READS_ONLY(0),
        /// Rate-limit writes only (default).
        WRITES_ONLY(1),
        /// Rate-limit all I/O.
        ALL_IO(2);

        final int value;

        Mode(int v) {
            this.value = v;
        }
    }

    /// `rocksdb_ratelimiter_t* rocksdb_ratelimiter_create(int64_t rate_bytes_per_sec, int64_t refill_period_us, int32_t fairness);`
    private static final MethodHandle MH_CREATE = NativeLibrary.downcall(
        "rocksdb_ratelimiter_create", FunctionDescriptor.of(ValueLayout.ADDRESS, ValueLayout.JAVA_LONG, ValueLayout.JAVA_LONG, ValueLayout.JAVA_INT)
    );
    /// `rocksdb_ratelimiter_t* rocksdb_ratelimiter_create_auto_tuned(int64_t rate_bytes_per_sec, int64_t refill_period_us, int32_t fairness);`
    private static final MethodHandle MH_CREATE_AUTO_TUNED = NativeLibrary.downcall(
        "rocksdb_ratelimiter_create_auto_tuned", FunctionDescriptor.of(ValueLayout.ADDRESS, ValueLayout.JAVA_LONG, ValueLayout.JAVA_LONG, ValueLayout.JAVA_INT)
    );
    /// `rocksdb_ratelimiter_t* rocksdb_ratelimiter_create_with_mode(int64_t rate_bytes_per_sec, int64_t refill_period_us, int32_t fairness, int mode, bool auto_tuned);`
    private static final MethodHandle MH_CREATE_WITH_MODE = NativeLibrary.downcall(
        "rocksdb_ratelimiter_create_with_mode", FunctionDescriptor.of(ValueLayout.ADDRESS, ValueLayout.JAVA_LONG, ValueLayout.JAVA_LONG, ValueLayout.JAVA_INT, ValueLayout.JAVA_INT, ValueLayout.JAVA_BYTE)
    );
    /// `void rocksdb_ratelimiter_destroy(rocksdb_ratelimiter_t*);`
    private static final MethodHandle MH_DESTROY = NativeLibrary.downcall(
        "rocksdb_ratelimiter_destroy", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS)
    );

    private RateLimiter(MemorySegment ptr) {
        super(ptr);
    }

    /// Creates a rate limiter with default refill period (100 ms) and fairness (10),
    /// limiting writes only.
    ///
    /// @param rateBytesPerSec maximum I/O rate in bytes per second
    /// @return a new [RateLimiter]; caller must close it
    public static RateLimiter create(MemorySize rateBytesPerSec) {
        return create(rateBytesPerSec, Duration.ofMillis(100), 10);
    }

    /// Creates a rate limiter limiting writes only.
    ///
    /// RocksDB documents no special meaning for a negative refill period, so this does not
    /// accept `null`.
    ///
    /// @param rateBytesPerSefirstc maximum I/O rate in bytes per second
    /// @param refillPeriod    refill interval, at microsecond resolution (default 100 ms)
    /// @param fairness        RateLimiter will allow at most 1 / fairness high-priority
    ///                        requests to wait when there are low-priority requests in flight (default 10)
    /// @return a new [RateLimiter]; caller must close it
    /// @throws NullPointerException     if `refillPeriod` is `null`
    /// @throws IllegalArgumentException if `refillPeriod` is negative
    public static RateLimiter create(MemorySize rateBytesPerSec, Duration refillPeriod, int fairness) {
        requireValidRefillPeriod(refillPeriod);
        try {
            MemorySegment ptr = (MemorySegment) MH_CREATE.invokeExact(
                    rateBytesPerSec.toBytes(), TimeUnit.MICROSECONDS.convert(refillPeriod), fairness);
            return new RateLimiter(ptr);
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("RateLimiter create failed", t);
        }
    }

    /// Creates an auto-tuned rate limiter that automatically adjusts the rate to
    /// achieve the target rate. Limits writes only.
    ///
    /// RocksDB documents no special meaning for a negative refill period, so this does not
    /// accept `null`.
    ///
    /// @param rateBytesPerSec target I/O rate in bytes per second
    /// @param refillPeriod    refill interval, at microsecond resolution (default 100 ms)
    /// @param fairness        see [#create(MemorySize, Duration, int)] (default 10)
    /// @return a new auto-tuned [RateLimiter]; caller must close it
    /// @throws NullPointerException     if `refillPeriod` is `null`
    /// @throws IllegalArgumentException if `refillPeriod` is negative
    public static RateLimiter createAutoTuned(MemorySize rateBytesPerSec, Duration refillPeriod, int fairness) {
        requireValidRefillPeriod(refillPeriod);
        try {
            MemorySegment ptr = (MemorySegment) MH_CREATE_AUTO_TUNED.invokeExact(
                    rateBytesPerSec.toBytes(), TimeUnit.MICROSECONDS.convert(refillPeriod), fairness);
            return new RateLimiter(ptr);
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("RateLimiter createAutoTuned failed", t);
        }
    }

    /// Creates an auto-tuned rate limiter with default refill period (100 ms) and
    /// fairness (10), limiting writes only.
    ///
    /// @param rateBytesPerSec target I/O rate in bytes per second
    /// @return a new auto-tuned [RateLimiter]; caller must close it
    public static RateLimiter createAutoTuned(MemorySize rateBytesPerSec) {
        return createAutoTuned(rateBytesPerSec, Duration.ofMillis(100), 10);
    }

    /// Creates a rate limiter with explicit mode and auto-tuning flag.
    ///
    /// RocksDB documents no special meaning for a negative refill period, so this does not
    /// accept `null`.
    ///
    /// @param rateBytesPerSec maximum I/O rate in bytes per second
    /// @param refillPeriod    refill interval, at microsecond resolution
    /// @param fairness        see [#create(MemorySize, Duration, int)]
    /// @param mode            which I/O types to rate-limit
    /// @param autoTuned       whether to enable automatic rate adjustment
    /// @return a new [RateLimiter]; caller must close it
    /// @throws NullPointerException     if `refillPeriod` is `null`
    /// @throws IllegalArgumentException if `refillPeriod` is negative
    public static RateLimiter createWithMode(MemorySize rateBytesPerSec, Duration refillPeriod,
            int fairness, Mode mode, boolean autoTuned) {
        requireValidRefillPeriod(refillPeriod);
        try {
            MemorySegment ptr = (MemorySegment) MH_CREATE_WITH_MODE.invokeExact(
                    rateBytesPerSec.toBytes(), TimeUnit.MICROSECONDS.convert(refillPeriod), fairness,
                    mode.value, NativeCalls.toByte(autoTuned));
            return new RateLimiter(ptr);
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("RateLimiter createWithMode failed", t);
        }
    }

    @Override
    protected void tryClose(MemorySegment ptr) throws Throwable {
        MH_DESTROY.invokeExact(ptr);
    }

    private static void requireValidRefillPeriod(Duration refillPeriod) {
        Objects.requireNonNull(refillPeriod, "refillPeriod must not be null");
        if (refillPeriod.isNegative()) {
            throw new IllegalArgumentException("refillPeriod must not be negative: " + refillPeriod);
        }
    }
}
