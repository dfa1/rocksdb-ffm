package io.github.dfa1.rocksdbffm.benchmark;

import io.github.dfa1.rocksdbffm.GuardBridge;
import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.BenchmarkMode;
import org.openjdk.jmh.annotations.Fork;
import org.openjdk.jmh.annotations.Measurement;
import org.openjdk.jmh.annotations.Mode;
import org.openjdk.jmh.annotations.OutputTimeUnit;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;
import org.openjdk.jmh.annotations.Warmup;

import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.ValueLayout;
import java.lang.invoke.MethodHandle;
import java.util.concurrent.TimeUnit;

/// Cost of the guard built into a `NativeLibrary.guardedDowncall` handle versus the same guard written by hand at the
/// call site, for one, two and three wrapper arguments. See
/// [ADR 0010](../../../../../../../../../docs/adr/0010-reclamation-domains.md).
///
/// Cheap libc calls stand in for a native call, so the guard dominates: `strlen` (one pointer), `memcmp` (two
/// pointers and a length) and `strtok_r` (three pointers, the last one a per-thread save slot). The shared
/// database stand-in is the first pointer of each, as `db` is of every `rocksdb_*` call. `raw*` reads the same
/// pointers with no guard at all. Run at `-t 1`, `-t 8` and `-t 18`: the receiver, and so its domain, is shared.
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
@State(Scope.Benchmark)
@Warmup(iterations = 3, time = 1)
@Measurement(iterations = 5, time = 1)
@Fork(value = 2, jvmArgsPrepend = {"--enable-native-access=ALL-UNNAMED", "--sun-misc-unsafe-memory-access=allow"})
public class GuardedHandleBenchmark {

    private static final Linker LINKER = Linker.nativeLinker();

    private static MethodHandle libc(String name, FunctionDescriptor fd) {
        return LINKER.downcallHandle(LINKER.defaultLookup().find(name).orElseThrow(), fd);
    }

    /// `size_t strlen(const char*)`: the return type is `long` on every 64-bit target.
    private static final MethodHandle MH_STRLEN = libc("strlen",
            FunctionDescriptor.of(ValueLayout.JAVA_LONG, ValueLayout.ADDRESS));
    /// `int memcmp(const void*, const void*, size_t)`
    private static final MethodHandle MH_MEMCMP = libc("memcmp",
            FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.JAVA_LONG));
    /// `char* strtok_r(char*, const char*, char**)`, its result read as an integer.
    private static final MethodHandle MH_STRTOK_R = libc("strtok_r",
            FunctionDescriptor.of(ValueLayout.JAVA_LONG, ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.ADDRESS));

    private static final MethodHandle MH_STRLEN_GUARDED = GuardBridge.guard(MH_STRLEN, GuardBridge.Db.class);
    private static final MethodHandle MH_MEMCMP_GUARDED = GuardBridge.guard(MH_MEMCMP,
            GuardBridge.Db.class, GuardBridge.Ptr.class);
    private static final MethodHandle MH_STRTOK_R_GUARDED = GuardBridge.guard(MH_STRTOK_R,
            GuardBridge.Db.class, GuardBridge.Ptr.class, GuardBridge.Ptr.class);

    /// The save slot `strtok_r` writes, one per thread, padded so neighbors do not share a cache line.
    @State(Scope.Thread)
    public static class Slot {
        GuardBridge.Ptr save;

        @Setup
        public void setup() {
            save = new GuardBridge.Ptr(Arena.ofAuto().allocate(256));
        }
    }

    GuardBridge.Db db;
    GuardBridge.Ptr str;
    GuardBridge.Ptr delim;

    @Setup
    public void setup() {
        db = new GuardBridge.Db(Arena.global().allocateFrom("x"));
        str = new GuardBridge.Ptr(Arena.global().allocateFrom("x"));
        delim = new GuardBridge.Ptr(Arena.global().allocateFrom(","));
    }

    @Benchmark
    public long raw1() throws Throwable {
        return (long) MH_STRLEN.invokeExact(db.dbPtr());
    }

    @Benchmark
    public long handWritten1() throws Throwable {
        GuardBridge.Db d = db;
        int token = d.begin();
        try {
            return (long) MH_STRLEN.invokeExact(d.dbPtr());
        } finally {
            d.end(token);
        }
    }

    @Benchmark
    public long guarded1() throws Throwable {
        return (long) MH_STRLEN_GUARDED.invokeExact(db);
    }

    @Benchmark
    public int raw2() throws Throwable {
        return (int) MH_MEMCMP.invokeExact(db.dbPtr(), str.ptr(), 1L);
    }

    @Benchmark
    public int handWritten2() throws Throwable {
        GuardBridge.Db d = db;
        int token = d.begin();
        try {
            return (int) MH_MEMCMP.invokeExact(d.dbPtr(), str.ptr(), 1L);
        } finally {
            d.end(token);
        }
    }

    @Benchmark
    public int guarded2() throws Throwable {
        return (int) MH_MEMCMP_GUARDED.invokeExact(db, str, 1L);
    }

    @Benchmark
    public long raw3(Slot slot) throws Throwable {
        return (long) MH_STRTOK_R.invokeExact(db.dbPtr(), delim.ptr(), slot.save.ptr());
    }

    @Benchmark
    public long handWritten3(Slot slot) throws Throwable {
        GuardBridge.Db d = db;
        int token = d.begin();
        try {
            return (long) MH_STRTOK_R.invokeExact(d.dbPtr(), delim.ptr(), slot.save.ptr());
        } finally {
            d.end(token);
        }
    }

    @Benchmark
    public long guarded3(Slot slot) throws Throwable {
        return (long) MH_STRTOK_R_GUARDED.invokeExact(db, delim, slot.save);
    }
}
