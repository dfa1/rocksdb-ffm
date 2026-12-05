package io.github.dfa1.rocksdbffm;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.lang.foreign.MemorySegment;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

/// [NativeLibrary#guard(MethodHandle, Class...)] with a Java method standing in for the downcall, so the call can be
/// made to block, throw or return at will.
class GuardedHandleTest {

    private static final CountDownLatch INSIDE = new CountDownLatch(1);
    private static final CountDownLatch RELEASE = new CountDownLatch(1);

    @SuppressWarnings("unused")
    private static long sum(MemorySegment db, MemorySegment options, long extra) {
        return db.address() + options.address() + extra;
    }

    @SuppressWarnings("unused")
    private static void blockUntilReleased(MemorySegment db, MemorySegment cf) throws InterruptedException {
        INSIDE.countDown();
        RELEASE.await();
    }

    @SuppressWarnings("unused")
    private static int explode(MemorySegment db) {
        throw new UnsupportedOperationException("boom");
    }

    private static MethodHandle handle(String name, Class<?> ret, Class<?>... params) throws ReflectiveOperationException {
        return MethodHandles.lookup().findStatic(GuardedHandleTest.class, name, MethodType.methodType(ret, params));
    }

    @Test
    void guard_passesResolvedPointersAndTheRestThrough(@TempDir Path dir) throws Throwable {
        // Given
        var sum = NativeLibrary.guard(handle("sum", long.class, MemorySegment.class, MemorySegment.class, long.class),
                Receiver.BASE_DB, NativeDB.class, ReadOptions.class);
        try (var opts = Options.newOptions().setCreateIfMissing(true);
             var db = RocksDB.openReadWrite(dir, opts);
             var ro = ReadOptions.newReadOptions()) {
            NativeDB receiver = db;

            // When
            long result = (long) sum.invokeExact(receiver, ro, 7L);

            // Then
            assertThat(result).isEqualTo(db.ptr().address() + ro.ptr().address() + 7L);
            assertThat(db.domain().openSections()).isZero();
        }
    }

    @Test
    void guard_onAClosedWrapper_throwsAndLeavesTheDomainBalanced(@TempDir Path dir) throws Throwable {
        // Given
        var sum = NativeLibrary.guard(handle("sum", long.class, MemorySegment.class, MemorySegment.class, long.class),
                Receiver.BASE_DB, NativeDB.class, ReadOptions.class);
        try (var opts = Options.newOptions().setCreateIfMissing(true);
             var db = RocksDB.openReadWrite(dir, opts)) {
            var ro = ReadOptions.newReadOptions();
            ro.close();
            NativeDB receiver = db;

            // When
            var thrown = catchThrowable(() -> {
                long ignored = (long) sum.invokeExact(receiver, ro, 7L);
            });

            // Then
            assertThat(thrown).isInstanceOf(IllegalStateException.class);
            assertThat(db.domain().openSections()).isZero();
        }
    }

    @Test
    void guard_whenTheCallThrows_exitsTheSectionAndRethrows(@TempDir Path dir) throws Throwable {
        // Given
        var explode = NativeLibrary.guard(handle("explode", int.class, MemorySegment.class), Receiver.BASE_DB, NativeDB.class);
        try (var opts = Options.newOptions().setCreateIfMissing(true);
             var db = RocksDB.openReadWrite(dir, opts)) {
            NativeDB receiver = db;

            // When
            var thrown = catchThrowable(() -> {
                int ignored = (int) explode.invokeExact(receiver);
            });

            // Then
            assertThat(thrown).isInstanceOf(UnsupportedOperationException.class);
            assertThat(db.domain().openSections()).isZero();
        }
    }

    @Test
    void guard_holdsTheDomainOpenForTheWholeCall(@TempDir Path dir) throws Throwable {
        // Given -- a void call parked on another thread, holding the section
        var blocked = NativeLibrary.guard(handle("blockUntilReleased", void.class, MemorySegment.class, MemorySegment.class),
                Receiver.BASE_DB, NativeDB.class, ColumnFamilyHandle.class);
        try (var opts = Options.newOptions().setCreateIfMissing(true)) {
            var db = RocksDB.openReadWrite(dir, opts);
            NativeDB receiver = db;
            ColumnFamilyHandle cf = db.getColumnFamily(ColumnFamilyName.DEFAULT);
            var caller = CompletableFuture.runAsync(() -> {
                try {
                    blocked.invokeExact(receiver, cf);
                } catch (Throwable t) {
                    throw new AssertionError(t);
                }
            });
            INSIDE.await();
            var openWhileInside = db.domain().openSections();

            // When
            var close = CompletableFuture.runAsync(db::close);
            var closeFinishedEarly = isDoneWithin(close, 300);
            RELEASE.countDown();
            caller.get(10, TimeUnit.SECONDS);
            close.get(10, TimeUnit.SECONDS);

            // Then
            assertThat(openWhileInside).isEqualTo(1);
            assertThat(closeFinishedEarly).isFalse();
        }
    }

    @Test
    void guard_rejectsAReceiverThatIsNotANativeDb() throws Exception {
        // Given
        var downcall = handle("sum", long.class, MemorySegment.class, MemorySegment.class, long.class);

        // When
        var thrown = catchThrowable(() -> NativeLibrary.guard(downcall, Receiver.BASE_DB, ReadOptions.class, ReadOptions.class));

        // Then
        assertThat(thrown).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void guard_rejectsAWrapperOverANonAddressParameter() throws Exception {
        // Given
        var downcall = handle("sum", long.class, MemorySegment.class, MemorySegment.class, long.class);

        // When
        var thrown = catchThrowable(() -> NativeLibrary.guard(downcall, Receiver.BASE_DB, NativeDB.class, ReadOptions.class, ReadOptions.class));

        // Then
        assertThat(thrown).isInstanceOf(IllegalArgumentException.class);
    }

    private static boolean isDoneWithin(CompletableFuture<?> future, long millis) {
        try {
            future.get(millis, TimeUnit.MILLISECONDS);
            return true;
        } catch (Exception _) {
            return false;
        }
    }
}
