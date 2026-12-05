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

/// Which pointer and which domain a guarded handle takes from its receiver: named at the declaration, never guessed.
class GuardedReceiverTest {

    private static final CountDownLatch INSIDE = new CountDownLatch(1);
    private static final CountDownLatch RELEASE = new CountDownLatch(1);

    /// A call-receiving child, shaped like a [Transaction] or [Checkpoint]: its own pointer and its own domain.
    private static final class Child extends NativeObjectChild {
        private final ChildDomain domain;

        Child(MemorySegment ptr) {
            super(ptr);
            this.domain = new ChildDomain();
        }

        ChildDomain domain() {
            return domain;
        }

        @Override
        protected void tryClose(MemorySegment ptr) {
        }
    }

    /// A receiver with no domain at all.
    private static final class Domainless extends NativeObject {
        Domainless(MemorySegment ptr) {
            super(ptr);
        }

        @Override
        protected void tryClose(MemorySegment ptr) {
        }
    }

    @SuppressWarnings("unused")
    private static long address(MemorySegment first) {
        return first.address();
    }

    @SuppressWarnings("unused")
    private static long second(MemorySegment first, MemorySegment second) {
        return first.address() + second.address();
    }

    @SuppressWarnings("unused")
    private static void block(MemorySegment first) throws InterruptedException {
        INSIDE.countDown();
        RELEASE.await();
    }

    private static MethodHandle handle(String name, Class<?> ret, Class<?>... params) throws ReflectiveOperationException {
        return MethodHandles.lookup().findStatic(GuardedReceiverTest.class, name, MethodType.methodType(ret, params));
    }

    @Test
    void baseDb_onATransactionDb_passesTheBasePointer(@TempDir Path dir) throws Throwable {
        // Given
        var baseAddress = NativeLibrary.guard(handle("address", long.class, MemorySegment.class), Receiver.BASE_DB, NativeDB.class);
        try (var opts = Options.newOptions().setCreateIfMissing(true);
             var txnDbOpts = TransactionDBOptions.newTransactionDBOptions();
             var db = RocksDB.openTransaction(dir, opts, txnDbOpts)) {
            NativeDB receiver = db;

            // When
            long address = (long) baseAddress.invokeExact(receiver);

            // Then -- the base rocksdb_t*, a different allocation from the transaction database's own pointer
            assertThat(address).isEqualTo(db.dbPtr().address());
            assertThat(address).isNotEqualTo(db.ptr().address());
        }
    }

    @Test
    void own_onATransactionDb_passesItsOwnPointer(@TempDir Path dir) throws Throwable {
        // Given
        var ownAddress = NativeLibrary.guard(handle("address", long.class, MemorySegment.class), Receiver.OWN, NativeDB.class);
        try (var opts = Options.newOptions().setCreateIfMissing(true);
             var txnDbOpts = TransactionDBOptions.newTransactionDBOptions();
             var db = RocksDB.openTransaction(dir, opts, txnDbOpts)) {
            NativeDB receiver = db;

            // When
            long address = (long) ownAddress.invokeExact(receiver);

            // Then
            assertThat(address).isEqualTo(db.ptr().address());
            assertThat(address).isNotEqualTo(db.dbPtr().address());
            assertThat(db.domain().openSections()).isZero();
        }
    }

    @Test
    void own_onAChild_passesItsPointerAndEntersItsOwnDomainOnly(@TempDir Path dir) throws Throwable {
        // Given
        var onChild = NativeLibrary.guard(handle("address", long.class, MemorySegment.class), Receiver.OWN, Child.class);
        try (var opts = Options.newOptions().setCreateIfMissing(true);
             var db = RocksDB.openReadWrite(dir, opts)) {
            var child = new Child(db.ptr());

            // When
            long address = (long) onChild.invokeExact(child);

            // Then
            assertThat(address).isEqualTo(child.ptr().address());
            assertThat(db.domain().openSections()).isZero();
            assertThat(child.domain().openSections()).isZero();
        }
    }

    @Test
    void childReceiver_holdsOnlyItsOwnDomainOpenForTheWholeCall(@TempDir Path dir) throws Throwable {
        // Given -- a call parked inside a child on another thread
        var blocked = NativeLibrary.guard(handle("block", void.class, MemorySegment.class), Receiver.OWN, Child.class);
        try (var opts = Options.newOptions().setCreateIfMissing(true);
             var db = RocksDB.openReadWrite(dir, opts)) {
            var child = new Child(db.ptr());
            var caller = CompletableFuture.runAsync(() -> {
                try {
                    blocked.invokeExact(child);
                } catch (Throwable t) {
                    throw new AssertionError(t);
                }
            });
            INSIDE.await();

            // When
            var grace = CompletableFuture.runAsync(child.domain()::synchronize);
            var graceFinishedEarly = isDoneWithin(grace, 300);
            var databaseGraceFinished = isDoneWithin(CompletableFuture.runAsync(db.domain()::synchronize), 10_000);
            RELEASE.countDown();
            caller.get(10, TimeUnit.SECONDS);
            grace.get(10, TimeUnit.SECONDS);

            // Then -- the child's grace period waited for the call, the database's did not
            assertThat(graceFinishedEarly).isFalse();
            assertThat(databaseGraceFinished).isTrue();
            assertThat(child.domain().openSections()).isZero();
        }
    }

    @Test
    void theReceiverIsTheFirstWrapperWithADomain_notNecessarilyTheFirstArgument(@TempDir Path dir) throws Throwable {
        // Given -- like BackupEngine's call: a domain-less object first, the database second
        var sum = NativeLibrary.guard(handle("second", long.class, MemorySegment.class, MemorySegment.class),
                Receiver.BASE_DB, Domainless.class, NativeDB.class);
        try (var opts = Options.newOptions().setCreateIfMissing(true);
             var db = RocksDB.openReadWrite(dir, opts)) {
            var engine = new Domainless(db.ptr());
            NativeDB receiver = db;

            // When
            long result = (long) sum.invokeExact(engine, receiver);

            // Then -- the database's pointer came from dbPtr(), the engine's from ptr(), both inside the section
            assertThat(result).isEqualTo(engine.ptr().address() + db.dbPtr().address());
            assertThat(db.domain().openSections()).isZero();
        }
    }

    @Test
    void baseDb_onAChild_isRejected() throws Exception {
        // Given
        var downcall = handle("address", long.class, MemorySegment.class);

        // When
        var thrown = catchThrowable(() -> NativeLibrary.guard(downcall, Receiver.BASE_DB, Child.class));

        // Then
        assertThat(thrown).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("base rocksdb_t*");
    }

    @Test
    void aReceiverWithoutADomain_isRejected() throws Exception {
        // Given
        var downcall = handle("address", long.class, MemorySegment.class);

        // When
        var thrown = catchThrowable(() -> NativeLibrary.guard(downcall, Receiver.OWN, Domainless.class));

        // Then
        assertThat(thrown).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("domain()");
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
