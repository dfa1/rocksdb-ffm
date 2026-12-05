package io.github.dfa1.rocksdbffm;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.lang.foreign.Arena;
import java.lang.foreign.ValueLayout;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

/// A database closed while another thread is inside a call on it waits for that call instead of freeing the
/// database under it. Before, an iterator scan or a `compactRange()` racing a close killed the JVM.
class CloseWaitsForInFlightCallsTest {

    private static final byte[] KEY = "k".getBytes();
    private static final byte[] VALUE = "v".getBytes();

    @Test
    void close_waitsForACallInFlightOnAnotherThread(@TempDir Path dir) throws Exception {
        // Given -- a reader parked inside a pinned get, holding a value that points into the database
        var inMapper = new CountDownLatch(1);
        var releaseMapper = new CountDownLatch(1);
        try (var opts = Options.newOptions().setCreateIfMissing(true)) {
            var db = RocksDB.openReadWrite(dir, opts);
            db.put(KEY, VALUE);
            var reader = CompletableFuture.supplyAsync(() -> {
                try (var arena = Arena.ofConfined()) {
                    return db.get(arena.allocateFrom(ValueLayout.JAVA_BYTE, KEY), value -> {
                        inMapper.countDown();
                        await(releaseMapper);
                        return value.byteSize();
                    });
                }
            });
            inMapper.await();

            // When
            var close = CompletableFuture.runAsync(db::close);
            var closeFinishedEarly = isDoneWithin(close, 300);
            releaseMapper.countDown();
            var read = reader.get(10, TimeUnit.SECONDS);
            close.get(10, TimeUnit.SECONDS);

            // Then -- the read finished against a live database, and only then did the close go through
            assertThat(closeFinishedEarly).isFalse();
            assertThat(read).isEqualTo((long) VALUE.length);
            assertThat(catchThrowable(() -> db.get(KEY))).isInstanceOf(IllegalStateException.class);
        }
    }

    @Test
    void dbClose_waitsForAnIteratorCallInFlightOnAnotherThread(@TempDir Path dir) throws Exception {
        // Given -- a scan parked inside an iterator's Mapper, holding a view of the current key
        var inMapper = new CountDownLatch(1);
        var releaseMapper = new CountDownLatch(1);
        try (var opts = Options.newOptions().setCreateIfMissing(true)) {
            var db = RocksDB.openReadWrite(dir, opts);
            db.put(KEY, VALUE);
            var iterator = db.newIterator();
            var reader = CompletableFuture.supplyAsync(() -> {
                iterator.seekToFirst();
                return iterator.key(key -> {
                    inMapper.countDown();
                    await(releaseMapper);
                    return key.byteSize();
                });
            });
            inMapper.await();

            // When
            var close = CompletableFuture.runAsync(db::close);
            var closeFinishedEarly = isDoneWithin(close, 300);
            releaseMapper.countDown();
            var read = reader.get(10, TimeUnit.SECONDS);
            close.get(10, TimeUnit.SECONDS);

            // Then -- the iterator was destroyed only once the Mapper returned
            assertThat(closeFinishedEarly).isFalse();
            assertThat(read).isEqualTo((long) KEY.length);
            assertThat(catchThrowable(iterator::isValid)).isInstanceOf(IllegalStateException.class);
        }
    }

    @Test
    void transactionClose_waitsForItsIteratorCallInFlightOnAnotherThread(@TempDir Path dir) throws Exception {
        // Given -- a transaction's iterator parked inside its Mapper
        var inMapper = new CountDownLatch(1);
        var releaseMapper = new CountDownLatch(1);
        try (var opts = Options.newOptions().setCreateIfMissing(true);
             var db = RocksDB.openOptimistic(dir, opts);
             var wo = WriteOptions.newWriteOptions();
             var ro = ReadOptions.newReadOptions()) {
            var txn = db.beginTransaction(wo);
            var cf = db.getColumnFamily(ColumnFamilyName.DEFAULT);
            txn.put(cf, KEY, VALUE);
            var iterator = txn.newIterator(cf, ro);
            var reader = CompletableFuture.supplyAsync(() -> {
                iterator.seekToFirst();
                return iterator.value(value -> {
                    inMapper.countDown();
                    await(releaseMapper);
                    return value.byteSize();
                });
            });
            inMapper.await();

            // When
            var close = CompletableFuture.runAsync(txn::close);
            var closeFinishedEarly = isDoneWithin(close, 300);
            releaseMapper.countDown();
            var read = reader.get(10, TimeUnit.SECONDS);
            close.get(10, TimeUnit.SECONDS);

            // Then
            assertThat(closeFinishedEarly).isFalse();
            assertThat(read).isEqualTo((long) VALUE.length);
            assertThat(catchThrowable(iterator::isValid)).isInstanceOf(IllegalStateException.class);
        }
    }

    @Test
    void iteratorClose_fromInsideItsOwnMapper_throwsInsteadOfWaitingForItself(@TempDir Path dir) {
        // Given
        try (var opts = Options.newOptions().setCreateIfMissing(true);
             var db = RocksDB.openReadWrite(dir, opts)) {
            db.put(KEY, VALUE);
            var iterator = db.newIterator();
            iterator.seekToFirst();

            // When
            var thrown = iterator.key(key -> catchThrowable(iterator::close));

            // Then -- refused before anything was released, so the iterator still works and closes normally after
            assertThat(thrown).isInstanceOf(IllegalStateException.class);
            assertThat(iterator.key()).isEqualTo(KEY);
            iterator.close();
        }
    }

    @Test
    void readOptionsClose_fromInsideItsIteratorsMapper_throwsAndReleasesNothing(@TempDir Path dir) {
        // Given
        try (var opts = Options.newOptions().setCreateIfMissing(true);
             var db = RocksDB.openReadWrite(dir, opts);
             var ro = ReadOptions.newReadOptions()) {
            db.put(KEY, VALUE);
            var iterator = db.newIterator(ro);
            iterator.seekToFirst();

            // When
            var thrown = iterator.key(key -> catchThrowable(ro::close));

            // Then -- refused before the swap, so neither the options nor the iterator was released
            assertThat(thrown).isInstanceOf(IllegalStateException.class);
            assertThat(iterator.key()).isEqualTo(KEY);
            iterator.close();
        }
    }

    @Test
    void transactionCommit_fromInsideItsIteratorsMapper_throwsAndCommitsNothing(@TempDir Path dir) {
        // Given
        try (var opts = Options.newOptions().setCreateIfMissing(true);
             var db = RocksDB.openOptimistic(dir, opts);
             var wo = WriteOptions.newWriteOptions();
             var ro = ReadOptions.newReadOptions()) {
            var txn = db.beginTransaction(wo);
            var cf = db.getColumnFamily(ColumnFamilyName.DEFAULT);
            txn.put(cf, KEY, VALUE);
            var iterator = txn.newIterator(cf, ro);
            iterator.seekToFirst();

            // When
            var thrown = iterator.value(value -> catchThrowable(txn::commit));

            // Then -- refused before the native commit: nothing is committed and the iterator still reads
            assertThat(thrown).isInstanceOf(IllegalStateException.class);
            assertThat(db.get(KEY)).isNull();
            assertThat(iterator.value()).isEqualTo(VALUE);
            txn.close();
        }
    }

    @Test
    void monitoringCall_racingAClose_endsWithIllegalStateExceptionAndCloseCompletes(@TempDir Path dir) throws Exception {
        // Given -- enough flushed data for verifyChecksum() to take a while, called in a loop on another thread
        var started = new CountDownLatch(1);
        try (var opts = Options.newOptions().setCreateIfMissing(true); var fo = FlushOptions.newFlushOptions()) {
            var db = RocksDB.openReadWrite(dir, opts);
            var value = new byte[4096];
            for (int i = 0; i < 5_000; i++) {
                db.put(String.format("key-%08d", i).getBytes(), value);
            }
            db.flush(fo);
            var verifier = CompletableFuture.supplyAsync(() -> {
                started.countDown();
                int calls = 0;
                while (true) {
                    try {
                        db.verifyChecksum();
                        db.getApproximateSizes(List.of(Range.of(KEY, VALUE)));
                        calls++;
                    } catch (IllegalStateException _) {
                        return calls;
                    }
                }
            });
            started.await();

            // When
            var close = CompletableFuture.runAsync(db::close);
            close.get(30, TimeUnit.SECONDS);
            var calls = verifier.get(30, TimeUnit.SECONDS);

            // Then -- no call ran against a freed database: the JVM is alive and the loop saw the close as an exception
            assertThat(calls).isNotNegative();
            assertThat(catchThrowable(db::verifyChecksum)).isInstanceOf(IllegalStateException.class);
        }
    }

    @Test
    void close_waitsForAnOpenSection_andMonitoringCallsMadeMeanwhileThrowAtOnce(@TempDir Path dir) throws Exception {
        // Given -- a call in flight on this database, held open by hand: the monitoring calls cannot be parked natively
        try (var opts = Options.newOptions().setCreateIfMissing(true);
             var ro = ReadOptions.newReadOptions()) {
            var db = RocksDB.openReadWrite(dir, opts);
            int token = db.enter();

            // When
            var close = CompletableFuture.runAsync(db::close);
            var closeFinishedEarly = isDoneWithin(close, 300);
            var verifyChecksum = catchThrowable(db::verifyChecksum);
            var verifyFileChecksums = catchThrowable(() -> db.verifyFileChecksums(ro));
            var approximateSizes = catchThrowable(() -> db.getApproximateSizes(List.of(Range.of(KEY, VALUE))));
            db.exit(token);
            close.get(10, TimeUnit.SECONDS);

            // Then
            assertThat(closeFinishedEarly).isFalse();
            assertThat(verifyChecksum).isInstanceOf(IllegalStateException.class);
            assertThat(verifyFileChecksums).isInstanceOf(IllegalStateException.class);
            assertThat(approximateSizes).isInstanceOf(IllegalStateException.class);
            assertThat(db.domain().openSections()).isZero();
        }
    }

    @Test
    void dropColumnFamily_waitsForACallInFlightOnTheHandle_thenLaterCallsThrow(@TempDir Path dir) throws Exception {
        // Given -- a reader parked inside a pinned get from the column family, holding a value that points into it
        var inMapper = new CountDownLatch(1);
        var releaseMapper = new CountDownLatch(1);
        try (var opts = Options.newOptions().setCreateIfMissing(true);
             var db = RocksDB.openReadWrite(dir, opts);
             var arena = Arena.ofShared()) {
            var cf = db.createColumnFamily(ColumnFamilyDescriptor.of(ColumnFamilyName.of("cf1")));
            db.put(cf, KEY, VALUE);
            var key = arena.allocateFrom(ValueLayout.JAVA_BYTE, KEY);
            var reader = CompletableFuture.supplyAsync(() -> db.get(cf, key, value -> {
                inMapper.countDown();
                await(releaseMapper);
                return value.byteSize();
            }));
            inMapper.await();

            // When
            var drop = CompletableFuture.runAsync(() -> db.dropColumnFamily(cf));
            var dropFinishedEarly = isDoneWithin(drop, 300);
            var getWhileDropping = catchThrowable(() -> db.get(cf, KEY));
            releaseMapper.countDown();
            var read = reader.get(10, TimeUnit.SECONDS);
            drop.get(10, TimeUnit.SECONDS);

            // Then -- the read finished against a live handle, and only then was it destroyed
            assertThat(dropFinishedEarly).isFalse();
            assertThat(getWhileDropping).isInstanceOf(IllegalStateException.class);
            assertThat(read).isEqualTo((long) VALUE.length);
            assertThat(catchThrowable(() -> db.get(cf, KEY))).isInstanceOf(IllegalStateException.class);
            assertThat(catchThrowable(cf::getId)).isInstanceOf(IllegalStateException.class);
            assertThat(db.domain().openSections()).isZero();
        }
    }

    @Test
    void dropColumnFamily_underSteadyLoadOnAnotherColumnFamily_doesNotWaitForever(@TempDir Path dir) throws Exception {
        // Given -- readers keep the database's in-flight count above zero the whole time
        var stop = new AtomicBoolean();
        try (var opts = Options.newOptions().setCreateIfMissing(true);
             var db = RocksDB.openReadWrite(dir, opts)) {
            var cf = db.createColumnFamily(ColumnFamilyDescriptor.of(ColumnFamilyName.of("cf1")));
            db.put(KEY, VALUE);
            var readers = IntStream.range(0, 4).mapToObj(_ -> CompletableFuture.runAsync(() -> {
                while (!stop.get()) {
                    db.get(KEY);
                }
            })).toList();

            // When
            var drop = CompletableFuture.runAsync(() -> db.dropColumnFamily(cf));
            var dropped = isDoneWithin(drop, 10_000);
            stop.set(true);
            for (var reader : readers) {
                reader.get(10, TimeUnit.SECONDS);
            }

            // Then
            assertThat(dropped).isTrue();
            assertThat(catchThrowable(() -> db.get(cf, KEY))).isInstanceOf(IllegalStateException.class);
        }
    }

    @Test
    void dropColumnFamily_fromInsideAMapper_throwsAndDropsNothing(@TempDir Path dir) {
        // Given
        try (var opts = Options.newOptions().setCreateIfMissing(true);
             var db = RocksDB.openReadWrite(dir, opts);
             var arena = Arena.ofConfined()) {
            var cf = db.createColumnFamily(ColumnFamilyDescriptor.of(ColumnFamilyName.of("cf1")));
            db.put(cf, KEY, VALUE);
            var key = arena.allocateFrom(ValueLayout.JAVA_BYTE, KEY);

            // When
            var thrown = db.get(cf, key, value -> catchThrowable(() -> db.dropColumnFamily(cf)));

            // Then -- refused before the native drop, so the column family is still there and usable
            assertThat(thrown).isInstanceOf(IllegalStateException.class);
            assertThat(db.get(cf, KEY)).isEqualTo(VALUE);
        }
    }

    private static boolean isDoneWithin(CompletableFuture<?> future, long millis) {
        try {
            future.get(millis, TimeUnit.MILLISECONDS);
            return true;
        } catch (Exception _) {
            return false;
        }
    }

    private static void await(CountDownLatch latch) {
        try {
            latch.await();
        } catch (InterruptedException _) {
            Thread.currentThread().interrupt();
        }
    }
}
