package io.github.dfa1.rocksdbffm;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static io.github.dfa1.rocksdbffm.TestBytes.directBuffer;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ColumnFamilyTest {

    // -----------------------------------------------------------------------
    // listColumnFamilies
    // -----------------------------------------------------------------------

    @Test
    void listColumnFamilies_returnsDefaultOnly_onNewDb(@TempDir Path dir) {
        // Given
        try (var opts = Options.newOptions().setCreateIfMissing(true);
             var _ = RocksDB.openReadWrite(dir, opts)) {
            // When
            List<ColumnFamilyName> families = RocksDB.listColumnFamilies(dir, opts);

            // Then
            assertThat(families).hasSize(1);
            assertThat(families.get(0)).isEqualTo(ColumnFamilyName.DEFAULT);
        }
    }

    // -----------------------------------------------------------------------
    // createColumnFamily / dropColumnFamily
    // -----------------------------------------------------------------------

    @Test
    void createColumnFamily_canPutAndGetInNewFamily(@TempDir Path dir) {
        // Given
        try (Options dbOpts = Options.newOptions().setCreateIfMissing(true); var db = RocksDB.openReadWrite(dir, dbOpts);
             var cf = db.createColumnFamily(ColumnFamilyDescriptor.of(ColumnFamilyName.of("cf1")))) {

            // When
            db.put(cf, "key".getBytes(), "value".getBytes());

            // Then
            assertThat(db.get(cf, "key".getBytes())).isEqualTo("value".getBytes());
        }
    }

    @Test
    void createColumnFamily_isolatedFromDefaultFamily(@TempDir Path dir) {
        // Given
        try (Options dbOpts = Options.newOptions().setCreateIfMissing(true); var db = RocksDB.openReadWrite(dir, dbOpts);
             var cf = db.createColumnFamily(ColumnFamilyDescriptor.of(ColumnFamilyName.of("cf1")))) {
            db.put("key".getBytes(), "default-value".getBytes());
            db.put(cf, "key".getBytes(), "cf-value".getBytes());

            // When
            var defaultResult = db.get("key".getBytes());
            var cfResult = db.get(cf, "key".getBytes());

            // Then
            assertThat(defaultResult).isEqualTo("default-value".getBytes());
            assertThat(cfResult).isEqualTo("cf-value".getBytes());
        }
    }

    @Test
    void dropColumnFamily_removesFamily(@TempDir Path dir) {
        // Given
        try (Options dbOpts = Options.newOptions().setCreateIfMissing(true); var db = RocksDB.openReadWrite(dir, dbOpts)) {
            var cf = db.createColumnFamily(ColumnFamilyDescriptor.of(ColumnFamilyName.of("to-drop")));
            db.put(cf, "key".getBytes(), "value".getBytes());

            // When
            db.dropColumnFamily(cf);
            cf.close();

            // Then — family list should only contain default
            try (var opts = Options.newOptions()) {
                List<ColumnFamilyName> families = RocksDB.listColumnFamilies(dir, opts);
                assertThat(families).containsExactly(ColumnFamilyName.DEFAULT);
            }
        }
    }

    @Test
    void dropColumnFamily_waitsForAReadStillUsingTheHandle(@TempDir Path dir) throws Exception {
        // Given — a pinned read on another thread is inside its mapper, holding the handle
        try (Options dbOpts = Options.newOptions().setCreateIfMissing(true);
             var db = RocksDB.openReadWrite(dir, dbOpts);
             Arena arena = Arena.ofShared()) {
            var cf = db.createColumnFamily(ColumnFamilyDescriptor.of(ColumnFamilyName.of("to-drop")));
            db.put(cf, "key".getBytes(), "value".getBytes());
            MemorySegment key = arena.allocateFrom(ValueLayout.JAVA_BYTE, "key".getBytes());
            var inMapper = new CountDownLatch(1);
            var releaseMapper = new CountDownLatch(1);
            var read = CompletableFuture.supplyAsync(() -> db.get(cf, key, value -> {
                inMapper.countDown();
                awaitUninterruptibly(releaseMapper);
                return value.byteSize();
            }));
            assertThat(inMapper.await(10, TimeUnit.SECONDS)).isTrue();

            // When
            var drop = CompletableFuture.runAsync(() -> db.dropColumnFamily(cf));
            Thread.sleep(200);
            boolean droppedWhileReading = drop.isDone();
            releaseMapper.countDown();
            drop.get(10, TimeUnit.SECONDS);

            // Then
            assertThat(droppedWhileReading).isFalse();
            assertThat(read.get(10, TimeUnit.SECONDS)).isEqualTo(5L);
            assertThatThrownBy(cf::getId).isInstanceOf(IllegalStateException.class);
        }
    }

    @Test
    void dropColumnFamily_insideACallback_throws(@TempDir Path dir) {
        // Given
        try (Options dbOpts = Options.newOptions().setCreateIfMissing(true);
             var db = RocksDB.openReadWrite(dir, dbOpts);
             Arena arena = Arena.ofConfined()) {
            var cf = db.createColumnFamily(ColumnFamilyDescriptor.of(ColumnFamilyName.of("kept")));
            db.put(cf, "key".getBytes(), "value".getBytes());
            MemorySegment key = arena.allocateFrom(ValueLayout.JAVA_BYTE, "key".getBytes());

            // When
            Throwable thrown = db.get(cf, key, value -> catchThrowable(() -> db.dropColumnFamily(cf)));

            // Then
            assertThat(thrown).isInstanceOf(IllegalStateException.class);
            assertThat(db.getColumnFamilies()).containsKey(ColumnFamilyName.of("kept"));
        }
    }

    private static void awaitUninterruptibly(CountDownLatch latch) {
        try {
            if (!latch.await(10, TimeUnit.SECONDS)) {
                throw new IllegalStateException("latch not released");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }

    // -----------------------------------------------------------------------
    // open
    // -----------------------------------------------------------------------

    @Test
    void open_persistsAndReadsAcrossReopens(@TempDir Path dir) {
        // Given — create a DB with a non-default CF and write data
        try (var opts = Options.newOptions().setCreateIfMissing(true);
             var db = RocksDB.openReadWrite(dir, opts);
             var cf = db.createColumnFamily(ColumnFamilyDescriptor.of(ColumnFamilyName.of("users")))) {
            db.put(cf, "alice".getBytes(), "data".getBytes());
        }

        // When — reopen with both CFs
        try (var opts = Options.newOptions().setCreateIfMissing(false);
             var db = RocksDB.openReadWrite(dir, opts,
                     List.of(ColumnFamilyDescriptor.of(ColumnFamilyName.DEFAULT),
                             ColumnFamilyDescriptor.of(ColumnFamilyName.of("users"))))) {
            var defaultCf = db.getColumnFamily(ColumnFamilyName.DEFAULT);
            var usersCf = db.getColumnFamily(ColumnFamilyName.of("users"));

            // Then
            assertThat(db.get(usersCf, "alice".getBytes())).isEqualTo("data".getBytes());
            assertThat(db.get(defaultCf, "alice".getBytes())).isNull();

        }
    }

    // -----------------------------------------------------------------------
    // ColumnFamilyHandle metadata
    // -----------------------------------------------------------------------

    @Test
    void columnFamilyHandle_returnsCorrectName(@TempDir Path dir) {
        // Given
        try (Options dbOpts = Options.newOptions().setCreateIfMissing(true); var db = RocksDB.openReadWrite(dir, dbOpts);
             var cf = db.createColumnFamily(ColumnFamilyDescriptor.of(ColumnFamilyName.of("my-cf")))) {

            // When
            var name = cf.getName();

            // Then
            assertThat(name).isEqualTo(ColumnFamilyName.of("my-cf"));
        }
    }

    @Test
    void columnFamilyHandle_defaultIdIsZero(@TempDir Path dir) {
        // Given
        try (var opts = Options.newOptions().setCreateIfMissing(true);
             var db = RocksDB.openReadWrite(dir, opts,
                     List.of(ColumnFamilyDescriptor.of(ColumnFamilyName.DEFAULT)))) {

            // When
            int id = db.getColumnFamily(ColumnFamilyName.DEFAULT).getId();

            // Then
            assertThat(id).isZero();
        }
    }

    // -----------------------------------------------------------------------
    // delete — CF overloads
    // -----------------------------------------------------------------------

    @Test
    void delete_removesKeyFromColumnFamily(@TempDir Path dir) {
        // Given
        try (Options dbOpts = Options.newOptions().setCreateIfMissing(true); var db = RocksDB.openReadWrite(dir, dbOpts);
             var cf = db.createColumnFamily(ColumnFamilyDescriptor.of(ColumnFamilyName.of("cf1")))) {
            db.put(cf, "k".getBytes(), "v".getBytes());

            // When
            db.delete(cf, "k".getBytes());

            // Then
            assertThat(db.get(cf, "k".getBytes())).isNull();
        }
    }

    // -----------------------------------------------------------------------
    // deleteRange — CF overloads
    // -----------------------------------------------------------------------

    @Test
    void deleteRange_removesKeyRangeFromColumnFamily(@TempDir Path dir) {
        // Given
        try (Options dbOpts = Options.newOptions().setCreateIfMissing(true); var db = RocksDB.openReadWrite(dir, dbOpts);
             var cf = db.createColumnFamily(ColumnFamilyDescriptor.of(ColumnFamilyName.of("cf1")))) {
            db.put(cf, "a".getBytes(), "1".getBytes());
            db.put(cf, "b".getBytes(), "2".getBytes());
            db.put(cf, "c".getBytes(), "3".getBytes());

            // When
            db.deleteRange(cf, "a".getBytes(), "c".getBytes());

            // Then
            assertThat(db.get(cf, "a".getBytes())).isNull();
            assertThat(db.get(cf, "b".getBytes())).isNull();
            assertThat(db.get(cf, "c".getBytes())).isEqualTo("3".getBytes());
        }
    }

    // -----------------------------------------------------------------------
    // keyMayExist — CF overloads
    // -----------------------------------------------------------------------

    @Test
    void keyMayExist_returnsTrueForPresentKey(@TempDir Path dir) {
        // Given
        try (Options dbOpts = Options.newOptions().setCreateIfMissing(true); var db = RocksDB.openReadWrite(dir, dbOpts);
             var cf = db.createColumnFamily(ColumnFamilyDescriptor.of(ColumnFamilyName.of("cf1")))) {
            db.put(cf, "k".getBytes(), "v".getBytes());

            // When
            var result = db.keyMayExist(cf, "k".getBytes());

            // Then
            assertThat(result).isTrue();
        }
    }

    @Test
    void keyMayExist_returnsFalseForAbsentKey(@TempDir Path dir) {
        // Given
        try (Options dbOpts = Options.newOptions().setCreateIfMissing(true); var db = RocksDB.openReadWrite(dir, dbOpts);
             var cf = db.createColumnFamily(ColumnFamilyDescriptor.of(ColumnFamilyName.of("cf1")))) {

            // When
            var result = db.keyMayExist(cf, "absent".getBytes());

            // Then
            assertThat(result).isFalse();
        }
    }

    // -----------------------------------------------------------------------
    // ByteBuffer / MemorySegment overloads
    // -----------------------------------------------------------------------

    @Test
    void put_get_byteBuffer_overload(@TempDir Path dir) {
        // Given
        try (Options dbOpts = Options.newOptions().setCreateIfMissing(true); var db = RocksDB.openReadWrite(dir, dbOpts);
             var cf = db.createColumnFamily(ColumnFamilyDescriptor.of(ColumnFamilyName.of("cf1")))) {
            ByteBuffer key = directBuffer("k");
            ByteBuffer val = directBuffer("v");

            // When
            db.put(cf, key, val);

            ByteBuffer getKey = directBuffer("k");
            ByteBuffer getVal = ByteBuffer.allocateDirect(64);

            // Then
            assertThat(db.get(cf, getKey, getVal)).isEqualTo(CopyResult.Copied.INSTANCE);
        }
    }

    @Test
    void get_byteBuffer_returnsNotEnoughCapacity_whenValueDoesNotFit(@TempDir Path dir) {
        // Given
        try (Options dbOpts = Options.newOptions().setCreateIfMissing(true); var db = RocksDB.openReadWrite(dir, dbOpts);
             var cf = db.createColumnFamily(ColumnFamilyDescriptor.of(ColumnFamilyName.of("cf1")))) {
            ByteBuffer key = directBuffer("k");
            ByteBuffer val = directBuffer("value");
            db.put(cf, key, val);

            ByteBuffer getKey = directBuffer("k");
            ByteBuffer getVal = ByteBuffer.allocateDirect(2);

            // When
            CopyResult result = db.get(cf, getKey, getVal);

            // Then
            assertThat(result).isEqualTo(new CopyResult.NotEnoughCapacity(5));
            assertThat(getVal.position()).isZero();
        }
    }

    // -----------------------------------------------------------------------
    // Iterator — CF overloads
    // -----------------------------------------------------------------------

    @Test
    void newIterator_scansKeysInColumnFamily(@TempDir Path dir) {
        // Given
        try (Options dbOpts = Options.newOptions().setCreateIfMissing(true); var db = RocksDB.openReadWrite(dir, dbOpts);
             var cf = db.createColumnFamily(ColumnFamilyDescriptor.of(ColumnFamilyName.of("cf1")))) {
            db.put(cf, "a".getBytes(), "1".getBytes());
            db.put(cf, "b".getBytes(), "2".getBytes());

            // When
            List<String> keys = new ArrayList<>();
            try (var it = db.newIterator(cf)) {
                for (it.seekToFirst(); it.isValid(); it.next()) {
                    keys.add(new String(it.key(), StandardCharsets.UTF_8));
                }
                it.checkError();
            }

            // Then
            assertThat(keys).containsExactly("a", "b");
        }
    }

    @Test
    void newIterator_doesNotSeeKeysFromOtherFamily(@TempDir Path dir) {
        // Given
        try (Options dbOpts = Options.newOptions().setCreateIfMissing(true); var db = RocksDB.openReadWrite(dir, dbOpts);
             var cf = db.createColumnFamily(ColumnFamilyDescriptor.of(ColumnFamilyName.of("cf1")))) {
            db.put("default-key".getBytes(), "x".getBytes());
            db.put(cf, "cf-key".getBytes(), "y".getBytes());

            // When — iterate over cf1
            List<String> keys = new ArrayList<>();
            try (var it = db.newIterator(cf)) {
                for (it.seekToFirst(); it.isValid(); it.next()) {
                    keys.add(new String(it.key(), StandardCharsets.UTF_8));
                }
            }

            // Then — only cf1 keys visible
            assertThat(keys).containsExactly("cf-key");
        }
    }

    // -----------------------------------------------------------------------
    // WriteBatch — CF overloads
    // -----------------------------------------------------------------------

    @Test
    void writeBatch_putAndDelete_inColumnFamily(@TempDir Path dir) {
        // Given
        try (Options dbOpts = Options.newOptions().setCreateIfMissing(true); var db = RocksDB.openReadWrite(dir, dbOpts);
             var cf = db.createColumnFamily(ColumnFamilyDescriptor.of(ColumnFamilyName.of("cf1")));
             var batch = WriteBatch.create()) {

            // When
            batch.put(cf, "k1".getBytes(), "v1".getBytes());
            batch.put(cf, "k2".getBytes(), "v2".getBytes());
            batch.delete(cf, "k1".getBytes());
            db.write(batch);

            // Then
            assertThat(db.get(cf, "k1".getBytes())).isNull();
            assertThat(db.get(cf, "k2".getBytes())).isEqualTo("v2".getBytes());
        }
    }

    @Test
    void writeBatch_deleteRange_inColumnFamily(@TempDir Path dir) {
        // Given
        try (Options dbOpts = Options.newOptions().setCreateIfMissing(true); var db = RocksDB.openReadWrite(dir, dbOpts);
             var cf = db.createColumnFamily(ColumnFamilyDescriptor.of(ColumnFamilyName.of("cf1")));
             var batch = WriteBatch.create()) {
            db.put(cf, "a".getBytes(), "1".getBytes());
            db.put(cf, "b".getBytes(), "2".getBytes());
            db.put(cf, "c".getBytes(), "3".getBytes());

            // When
            batch.deleteRange(cf, "a".getBytes(), "c".getBytes());
            db.write(batch);

            // Then
            assertThat(db.get(cf, "a".getBytes())).isNull();
            assertThat(db.get(cf, "b".getBytes())).isNull();
            assertThat(db.get(cf, "c".getBytes())).isEqualTo("3".getBytes());
        }
    }

    // -----------------------------------------------------------------------
    // flush / getProperty — CF overloads
    // -----------------------------------------------------------------------

    @Test
    void flush_columnFamily(@TempDir Path dir) {
        // Given
        try (Options dbOpts = Options.newOptions().setCreateIfMissing(true); var db = RocksDB.openReadWrite(dir, dbOpts);
             var cf = db.createColumnFamily(ColumnFamilyDescriptor.of(ColumnFamilyName.of("cf1")));
             var flushOpts = FlushOptions.newFlushOptions().setWait(true)) {
            db.put(cf, "k".getBytes(), "v".getBytes());

            // When
            ThrowingCallable action = () -> db.flush(cf, flushOpts);

            // Then
            assertThatCode(action).doesNotThrowAnyException();
        }
    }

    @Test
    void getProperty_columnFamily(@TempDir Path dir) {
        // Given
        try (Options dbOpts = Options.newOptions().setCreateIfMissing(true); var db = RocksDB.openReadWrite(dir, dbOpts);
             var cf = db.createColumnFamily(ColumnFamilyDescriptor.of(ColumnFamilyName.of("cf1")))) {

            // When
            var prop = db.getProperty(cf, Property.NUM_ENTRIES_ACTIVE_MEM_TABLE);

            // Then
            assertThat(prop).isPresent();
        }
    }

    @Test
    void createColumnFamily_withoutOptions_survivesAnAccidentalCloseOfTheSharedDefault(@TempDir Path dir) {
        // Given
        Options.DEFAULTS.close();

        // When
        try (Options dbOpts = Options.newOptions().setCreateIfMissing(true); var db = RocksDB.openReadWrite(dir, dbOpts);
             var cf = db.createColumnFamily(ColumnFamilyDescriptor.of(ColumnFamilyName.of("cf1")))) {
            var name = cf.getName();

            // Then
            assertThat(name).isEqualTo(ColumnFamilyName.of("cf1"));
        }
    }

    // -----------------------------------------------------------------------
    // compactRange — column family overloads
    // -----------------------------------------------------------------------

    @Test
    void compactRange_ofAColumnFamily_keepsItsData(@TempDir Path dir) {
        // Given
        try (Options dbOpts = Options.newOptions().setCreateIfMissing(true); var db = RocksDB.openReadWrite(dir, dbOpts);
             var flushOptions = FlushOptions.newFlushOptions()) {
            var cf = db.createColumnFamily(ColumnFamilyDescriptor.of(ColumnFamilyName.of("cf1")));
            db.put(cf, "a".getBytes(), "1".getBytes());
            db.put(cf, "z".getBytes(), "2".getBytes());
            db.flush(cf, flushOptions);

            // When
            db.compactRange(cf);
            db.compactRange(cf, "a".getBytes(), "m".getBytes());

            // Then
            assertThat(db.get(cf, "a".getBytes())).isEqualTo("1".getBytes());
            assertThat(db.get(cf, "z".getBytes())).isEqualTo("2".getBytes());
        }
    }
}
