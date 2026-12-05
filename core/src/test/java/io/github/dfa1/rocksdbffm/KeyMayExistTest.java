package io.github.dfa1.rocksdbffm;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.nio.ByteBuffer;
import java.nio.file.Path;
import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

class KeyMayExistTest {

    // -----------------------------------------------------------------------
    // byte[] variants
    // -----------------------------------------------------------------------

    @Test
    void keyMayExist_returnsFalse_forAbsentKey(@TempDir Path dir) {
        // Given
        try (Options dbOpts = Options.newOptions().setCreateIfMissing(true); var db = RocksDB.openReadWrite(dir, dbOpts)) {

            // When
            var result = db.keyMayExist("ghost".getBytes());

            // Then — Bloom filter must rule out a key that was never written
            assertThat(result).isFalse();
        }
    }

    @Test
    void keyMayExist_returnsTrue_forPresentKey(@TempDir Path dir) {
        // Given
        try (Options dbOpts = Options.newOptions().setCreateIfMissing(true); var db = RocksDB.openReadWrite(dir, dbOpts)) {
            db.put("k".getBytes(), "v".getBytes());

            // When
            var result = db.keyMayExist("k".getBytes());

            // Then
            assertThat(result).isTrue();
        }
    }

    @Test
    void keyMayExist_mayReturnTrue_afterDelete(@TempDir Path dir) {
        // Given — Bloom filters are additive; a deleted key may still pass the filter.
        // This test just asserts no exception is thrown and the result is a boolean.
        try (Options dbOpts = Options.newOptions().setCreateIfMissing(true); var db = RocksDB.openReadWrite(dir, dbOpts)) {
            db.put("k".getBytes(), "v".getBytes());
            db.delete("k".getBytes());

            // When
            ThrowingCallable action = () -> db.keyMayExist("k".getBytes());

            // Then — result is unspecified but must not throw
            assertThatCode(action).doesNotThrowAnyException();
        }
    }

    // -----------------------------------------------------------------------
    // ReadOptions overload (snapshot-pinned check)
    // -----------------------------------------------------------------------

    @Test
    void keyMayExist_withReadOptions_snapshot(@TempDir Path dir) {
        // Given
        try (Options dbOpts = Options.newOptions().setCreateIfMissing(true); var db = RocksDB.openReadWrite(dir, dbOpts)) {
            try (Snapshot snap = db.getSnapshot();
                 ReadOptions ro = ReadOptions.newReadOptions().setSnapshot(snap)) {

                db.put("added-after-snap".getBytes(), "v".getBytes());

                // When — key written after the snapshot
                boolean result = db.keyMayExist(ro, "added-after-snap".getBytes());

                // Then — Bloom filter may or may not say present; just must not throw
                // (Bloom filters are not snapshot-aware at the filter level, but the
                //  subsequent Get would respect the snapshot boundary)
                assertThat(result).isIn(true, false);
            }
        }
    }

    // -----------------------------------------------------------------------
    // ByteBuffer variant
    // -----------------------------------------------------------------------

    @Test
    void keyMayExist_byteBuffer_returnsFalse_forAbsentKey(@TempDir Path dir) {
        // Given
        try (Options dbOpts = Options.newOptions().setCreateIfMissing(true); var db = RocksDB.openReadWrite(dir, dbOpts)) {
            ByteBuffer key = ByteBuffer.allocateDirect(5);
            key.put("ghost".getBytes()).flip();

            // When
            var result = db.keyMayExist(key);

            // Then
            assertThat(result).isFalse();
        }
    }

    @Test
    void keyMayExist_byteBuffer_returnsTrue_forPresentKey(@TempDir Path dir) {
        // Given
        try (Options dbOpts = Options.newOptions().setCreateIfMissing(true); var db = RocksDB.openReadWrite(dir, dbOpts)) {
            db.put("hello".getBytes(), "world".getBytes());
            ByteBuffer key = ByteBuffer.allocateDirect(5);
            key.put("hello".getBytes()).flip();

            // When
            var result = db.keyMayExist(key);

            // Then
            assertThat(result).isTrue();
        }
    }

    // -----------------------------------------------------------------------
    // MemorySegment variant
    // -----------------------------------------------------------------------

    @Test
    void keyMayExist_memorySegment_returnsFalse_forAbsentKey(@TempDir Path dir) {
        // Given
        try (Options dbOpts = Options.newOptions().setCreateIfMissing(true); var db = RocksDB.openReadWrite(dir, dbOpts);
             Arena arena = Arena.ofConfined()) {
            MemorySegment key = arena.allocateFrom("ghost");
            // allocateFrom adds a null terminator — use reinterpret to strip it
            MemorySegment keyNoNul = key.reinterpret(5);

            // When
            var result = db.keyMayExist(keyNoNul);

            // Then
            assertThat(result).isFalse();
        }
    }

    @Test
    void keyMayExist_memorySegment_returnsTrue_forPresentKey(@TempDir Path dir) {
        // Given
        try (Options dbOpts = Options.newOptions().setCreateIfMissing(true); var db = RocksDB.openReadWrite(dir, dbOpts);
             Arena arena = Arena.ofConfined()) {
            db.put("hi".getBytes(), "there".getBytes());
            MemorySegment key = arena.allocate(2);
            key.setAtIndex(ValueLayout.JAVA_BYTE, 0, (byte) 'h');
            key.setAtIndex(ValueLayout.JAVA_BYTE, 1, (byte) 'i');

            // When
            var result = db.keyMayExist(key);

            // Then
            assertThat(result).isTrue();
        }
    }

    // -----------------------------------------------------------------------
    // Column family overloads — all three tiers + ReadOptions
    // -----------------------------------------------------------------------

    @Test
    void keyMayExist_cf_byteArray_returnsFalse_forAbsentKey(@TempDir Path dir) {
        // Given
        try (var opts = Options.newOptions().setCreateIfMissing(true);
             var db = RocksDB.openReadWrite(dir, opts);
             var cf = db.createColumnFamily(ColumnFamilyDescriptor.of(ColumnFamilyName.of("test")))) {

            // When
            var result = db.keyMayExist(cf, "ghost".getBytes());

            // Then
            assertThat(result).isFalse();
        }
    }

    @Test
    void keyMayExist_cf_byteArray_returnsTrue_forPresentKey(@TempDir Path dir) {
        // Given
        try (var opts = Options.newOptions().setCreateIfMissing(true);
             var db = RocksDB.openReadWrite(dir, opts);
             var cf = db.createColumnFamily(ColumnFamilyDescriptor.of(ColumnFamilyName.of("test")))) {
            db.put(cf, "k".getBytes(), "v".getBytes());

            // When
            var result = db.keyMayExist(cf, "k".getBytes());

            // Then
            assertThat(result).isTrue();
        }
    }

    @Test
    void keyMayExist_cf_withReadOptions_doesNotThrow(@TempDir Path dir) {
        // Given
        try (var opts = Options.newOptions().setCreateIfMissing(true);
             var db = RocksDB.openReadWrite(dir, opts);
             var cf = db.createColumnFamily(ColumnFamilyDescriptor.of(ColumnFamilyName.of("test")));
             var snap = db.getSnapshot();
             var ro = ReadOptions.newReadOptions().setSnapshot(snap)) {
            db.put(cf, "k".getBytes(), "v".getBytes());

            // When — key written after snapshot; result is unspecified but must not throw
            boolean result = db.keyMayExist(cf, ro, "k".getBytes());

            // Then
            assertThat(result).isIn(true, false);
        }
    }

    @Test
    void keyMayExist_cf_byteBuffer_returnsFalse_forAbsentKey(@TempDir Path dir) {
        // Given
        try (var opts = Options.newOptions().setCreateIfMissing(true);
             var db = RocksDB.openReadWrite(dir, opts);
             var cf = db.createColumnFamily(ColumnFamilyDescriptor.of(ColumnFamilyName.of("test")))) {
            ByteBuffer key = ByteBuffer.allocateDirect(5);
            key.put("ghost".getBytes()).flip();

            // When
            var result = db.keyMayExist(cf, key);

            // Then
            assertThat(result).isFalse();
        }
    }

    @Test
    void keyMayExist_cf_byteBuffer_returnsTrue_forPresentKey(@TempDir Path dir) {
        // Given
        try (var opts = Options.newOptions().setCreateIfMissing(true);
             var db = RocksDB.openReadWrite(dir, opts);
             var cf = db.createColumnFamily(ColumnFamilyDescriptor.of(ColumnFamilyName.of("test")))) {
            db.put(cf, "hello".getBytes(), "world".getBytes());
            ByteBuffer key = ByteBuffer.allocateDirect(5);
            key.put("hello".getBytes()).flip();

            // When
            var result = db.keyMayExist(cf, key);

            // Then
            assertThat(result).isTrue();
        }
    }

    @Test
    void keyMayExist_cf_memorySegment_returnsFalse_forAbsentKey(@TempDir Path dir) {
        // Given
        try (var opts = Options.newOptions().setCreateIfMissing(true);
             var db = RocksDB.openReadWrite(dir, opts);
             var cf = db.createColumnFamily(ColumnFamilyDescriptor.of(ColumnFamilyName.of("test")));
             Arena arena = Arena.ofConfined()) {
            MemorySegment key = arena.allocateFrom("ghost").reinterpret(5);

            // When
            var result = db.keyMayExist(cf, key);

            // Then
            assertThat(result).isFalse();
        }
    }

    @Test
    void keyMayExist_cf_memorySegment_returnsTrue_forPresentKey(@TempDir Path dir) {
        // Given
        try (var opts = Options.newOptions().setCreateIfMissing(true);
             var db = RocksDB.openReadWrite(dir, opts);
             var cf = db.createColumnFamily(ColumnFamilyDescriptor.of(ColumnFamilyName.of("test")));
             Arena arena = Arena.ofConfined()) {
            db.put(cf, "hi".getBytes(), "there".getBytes());
            MemorySegment key = arena.allocate(2);
            key.setAtIndex(ValueLayout.JAVA_BYTE, 0, (byte) 'h');
            key.setAtIndex(ValueLayout.JAVA_BYTE, 1, (byte) 'i');

            // When
            var result = db.keyMayExist(cf, key);

            // Then
            assertThat(result).isTrue();
        }
    }

    // -----------------------------------------------------------------------
    // TtlDB — non-CF overloads
    // -----------------------------------------------------------------------

    @Test
    void keyMayExist_ttlDb_byteArray_doesNotThrow_forAbsentKey(@TempDir Path dir) {
        // Given — TtlDB Bloom filter configuration does not guarantee false for absent keys;
        // the contract is that false means "definitely absent", true means "may exist".
        try (var opts = Options.newOptions().setCreateIfMissing(true);
             var db = RocksDB.openTtl(dir, opts, Duration.ofSeconds(60))) {

            // When
            var result = db.keyMayExist("ghost".getBytes());

            // Then — must not throw; result is unspecified
            assertThat(result).isIn(true, false);
        }
    }

    @Test
    void keyMayExist_ttlDb_byteArray_returnsTrue_forPresentKey(@TempDir Path dir) {
        // Given
        try (var opts = Options.newOptions().setCreateIfMissing(true);
             var db = RocksDB.openTtl(dir, opts, Duration.ofSeconds(60))) {
            db.put("k".getBytes(), "v".getBytes());

            // When
            var result = db.keyMayExist("k".getBytes());

            // Then
            assertThat(result).isTrue();
        }
    }

    @Test
    void keyMayExist_ttlDb_byteBuffer_returnsTrue_forPresentKey(@TempDir Path dir) {
        // Given
        try (var opts = Options.newOptions().setCreateIfMissing(true);
             var db = RocksDB.openTtl(dir, opts, Duration.ofSeconds(60))) {
            db.put("hello".getBytes(), "world".getBytes());
            ByteBuffer key = ByteBuffer.allocateDirect(5);
            key.put("hello".getBytes()).flip();

            // When
            var result = db.keyMayExist(key);

            // Then
            assertThat(result).isTrue();
        }
    }

    @Test
    void keyMayExist_ttlDb_memorySegment_returnsTrue_forPresentKey(@TempDir Path dir) {
        // Given
        try (var opts = Options.newOptions().setCreateIfMissing(true);
             var db = RocksDB.openTtl(dir, opts, Duration.ofSeconds(60));
             Arena arena = Arena.ofConfined()) {
            db.put("hi".getBytes(), "there".getBytes());
            MemorySegment key = arena.allocate(2);
            key.setAtIndex(ValueLayout.JAVA_BYTE, 0, (byte) 'h');
            key.setAtIndex(ValueLayout.JAVA_BYTE, 1, (byte) 'i');

            // When
            var result = db.keyMayExist(key);

            // Then
            assertThat(result).isTrue();
        }
    }

    // -----------------------------------------------------------------------
    // TtlDB — CF overloads
    // -----------------------------------------------------------------------

    @Test
    void keyMayExist_ttlDb_cf_doesNotThrow_forAbsentKey(@TempDir Path dir) {
        // Given — same Bloom filter caveat as non-CF TtlDB variant
        try (var opts = Options.newOptions().setCreateIfMissing(true);
             var db = RocksDB.openTtl(dir, opts, Duration.ofSeconds(60));
             var cf = db.createColumnFamily(ColumnFamilyDescriptor.of(ColumnFamilyName.of("test")))) {

            // When
            var result = db.keyMayExist(cf, "ghost".getBytes());

            // Then — must not throw; result is unspecified
            assertThat(result).isIn(true, false);
        }
    }

    @Test
    void keyMayExist_ttlDb_cf_returnsTrue_forPresentKey(@TempDir Path dir) {
        // Given
        try (var opts = Options.newOptions().setCreateIfMissing(true);
             var db = RocksDB.openTtl(dir, opts, Duration.ofSeconds(60));
             var cf = db.createColumnFamily(ColumnFamilyDescriptor.of(ColumnFamilyName.of("test")))) {
            db.put(cf, "k".getBytes(), "v".getBytes());

            // When
            var result = db.keyMayExist(cf, "k".getBytes());

            // Then
            assertThat(result).isTrue();
        }
    }

    @Test
    void keyMayExist_ttlDb_cf_byteBuffer_returnsTrue_forPresentKey(@TempDir Path dir) {
        // Given
        try (var opts = Options.newOptions().setCreateIfMissing(true);
             var db = RocksDB.openTtl(dir, opts, Duration.ofSeconds(60));
             var cf = db.createColumnFamily(ColumnFamilyDescriptor.of(ColumnFamilyName.of("test")))) {
            db.put(cf, "hello".getBytes(), "world".getBytes());
            ByteBuffer key = ByteBuffer.allocateDirect(5);
            key.put("hello".getBytes()).flip();

            // When
            var result = db.keyMayExist(cf, key);

            // Then
            assertThat(result).isTrue();
        }
    }

    @Test
    void keyMayExist_ttlDb_cf_memorySegment_returnsTrue_forPresentKey(@TempDir Path dir) {
        // Given
        try (var opts = Options.newOptions().setCreateIfMissing(true);
             var db = RocksDB.openTtl(dir, opts, Duration.ofSeconds(60));
             var cf = db.createColumnFamily(ColumnFamilyDescriptor.of(ColumnFamilyName.of("test")));
             Arena arena = Arena.ofConfined()) {
            db.put(cf, "hi".getBytes(), "there".getBytes());
            MemorySegment key = arena.allocate(2);
            key.setAtIndex(ValueLayout.JAVA_BYTE, 0, (byte) 'h');
            key.setAtIndex(ValueLayout.JAVA_BYTE, 1, (byte) 'i');

            // When
            var result = db.keyMayExist(cf, key);

            // Then
            assertThat(result).isTrue();
        }
    }

    // -----------------------------------------------------------------------
    // keyMayExist — blob files, ReadOnlyDB, SecondaryDB (gained via RocksDBReadOperations)
    // -----------------------------------------------------------------------

    @Test
    void keyMayExist_blobDb_returnsTrue_forPresentKey(@TempDir Path dir) {
        // Given
        try (Options dbOpts = Options.newOptions().setCreateIfMissing(true).setEnableBlobFiles(true); var db = RocksDB.openReadWrite(dir, dbOpts)) {
            db.put("hi".getBytes(), "there".getBytes());

            // When
            var result = db.keyMayExist("hi".getBytes());

            // Then
            assertThat(result).isTrue();
        }
    }

    @Test
    void keyMayExist_readOnlyDb_returnsTrue_forPresentKey(@TempDir Path dir) {
        // Given
        try (Options rwOpts = Options.newOptions().setCreateIfMissing(true); var rw = RocksDB.openReadWrite(dir, rwOpts)) {
            rw.put("hi".getBytes(), "there".getBytes());
        }

        // When
        try (var ro = RocksDB.openReadOnly(dir)) {
            var result = ro.keyMayExist("hi".getBytes());

            // Then
            assertThat(result).isTrue();
        }
    }

    @Test
    void keyMayExist_secondaryDb_returnsTrue_forPresentKey(@TempDir Path primaryDir, @TempDir Path secondaryDir) {
        // Given
        try (var opts = Options.newOptions().setCreateIfMissing(true);
             var primary = RocksDB.openReadWrite(primaryDir, opts)) {
            primary.put("hi".getBytes(), "there".getBytes());
        }

        try (var opts = Options.newOptions();
             var secondary = RocksDB.openSecondary(primaryDir, secondaryDir, opts)) {
            secondary.tryCatchUpWithPrimary();

            // When
            var result = secondary.keyMayExist("hi".getBytes());

            // Then
            assertThat(result).isTrue();
        }
    }
}
