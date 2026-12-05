package io.github.dfa1.rocksdbffm;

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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RocksIteratorTest {

    // -----------------------------------------------------------------------
    // Forward iteration
    // -----------------------------------------------------------------------

    @Test
    void seekToFirst_iteratesAllKeysInOrder(@TempDir Path dir) {
        // Given
        try (Options dbOpts = Options.newOptions().setCreateIfMissing(true); var db = RocksDB.openReadWrite(dir, dbOpts)) {
            db.put("b".getBytes(), "2".getBytes());
            db.put("a".getBytes(), "1".getBytes());
            db.put("c".getBytes(), "3".getBytes());

            // When
            List<String> keys = new ArrayList<>();
            try (RocksIterator it = db.newIterator()) {
                for (it.seekToFirst(); it.isValid(); it.next()) {
                    keys.add(new String(it.key()));
                }
                it.checkError();
            }

            // Then
            assertThat(keys).containsExactly("a", "b", "c");
        }
    }

    @Test
    void seekToLast_iteratesAllKeysInReverseOrder(@TempDir Path dir) {
        // Given
        try (Options dbOpts = Options.newOptions().setCreateIfMissing(true); var db = RocksDB.openReadWrite(dir, dbOpts)) {
            db.put("a".getBytes(), "1".getBytes());
            db.put("b".getBytes(), "2".getBytes());
            db.put("c".getBytes(), "3".getBytes());

            // When
            List<String> keys = new ArrayList<>();
            try (RocksIterator it = db.newIterator()) {
                for (it.seekToLast(); it.isValid(); it.prev()) {
                    keys.add(new String(it.key()));
                }
                it.checkError();
            }

            // Then
            assertThat(keys).containsExactly("c", "b", "a");
        }
    }

    // -----------------------------------------------------------------------
    // Seek
    // -----------------------------------------------------------------------

    @Test
    void seek_positionsAtFirstKeyGreaterOrEqual(@TempDir Path dir) {
        // Given
        try (Options dbOpts = Options.newOptions().setCreateIfMissing(true); var db = RocksDB.openReadWrite(dir, dbOpts)) {
            db.put("a".getBytes(), "1".getBytes());
            db.put("c".getBytes(), "3".getBytes());
            db.put("e".getBytes(), "5".getBytes());

            // When
            try (RocksIterator it = db.newIterator()) {
                it.seek("b".getBytes());

                // Then — "b" doesn't exist, should land on "c"
                assertThat(it.isValid()).isTrue();
                assertThat(it.key()).isEqualTo("c".getBytes());
                assertThat(it.value()).isEqualTo("3".getBytes());
            }
        }
    }

    @Test
    void seek_exactMatch(@TempDir Path dir) {
        // Given
        try (Options dbOpts = Options.newOptions().setCreateIfMissing(true); var db = RocksDB.openReadWrite(dir, dbOpts)) {
            db.put("a".getBytes(), "1".getBytes());
            db.put("b".getBytes(), "2".getBytes());

            // When
            try (RocksIterator it = db.newIterator()) {
                it.seek("b".getBytes());

                // Then
                assertThat(it.isValid()).isTrue();
                assertThat(it.key()).isEqualTo("b".getBytes());
            }
        }
    }

    @Test
    void seek_pastLastKey_isInvalid(@TempDir Path dir) {
        // Given
        try (Options dbOpts = Options.newOptions().setCreateIfMissing(true); var db = RocksDB.openReadWrite(dir, dbOpts)) {
            db.put("a".getBytes(), "1".getBytes());

            // When
            try (RocksIterator it = db.newIterator()) {
                it.seek("z".getBytes());

                // Then
                assertThat(it.isValid()).isFalse();
            }
        }
    }

    @Test
    void seekForPrev_positionsAtLastKeyLessOrEqual(@TempDir Path dir) {
        // Given
        try (Options dbOpts = Options.newOptions().setCreateIfMissing(true); var db = RocksDB.openReadWrite(dir, dbOpts)) {
            db.put("a".getBytes(), "1".getBytes());
            db.put("c".getBytes(), "3".getBytes());
            db.put("e".getBytes(), "5".getBytes());

            // When
            try (RocksIterator it = db.newIterator()) {
                it.seekForPrev("d".getBytes());

                // Then — "d" doesn't exist, should land on "c"
                assertThat(it.isValid()).isTrue();
                assertThat(it.key()).isEqualTo("c".getBytes());
            }
        }
    }

    @Test
    void seekForPrev_atExactMatch_positionsAtTarget(@TempDir Path dir) {
        // Given
        try (Options dbOpts = Options.newOptions().setCreateIfMissing(true); var db = RocksDB.openReadWrite(dir, dbOpts)) {
            db.put("a".getBytes(), "1".getBytes());
            db.put("c".getBytes(), "3".getBytes());
            db.put("e".getBytes(), "5".getBytes());

            // When
            try (RocksIterator it = db.newIterator()) {
                it.seekForPrev("c".getBytes());

                // Then
                assertThat(it.isValid()).isTrue();
                assertThat(it.key()).isEqualTo("c".getBytes());
            }
        }
    }

    @Test
    void seekForPrev_belowAllKeys_isInvalid(@TempDir Path dir) {
        // Given
        try (Options dbOpts = Options.newOptions().setCreateIfMissing(true); var db = RocksDB.openReadWrite(dir, dbOpts)) {
            db.put("c".getBytes(), "3".getBytes());
            db.put("e".getBytes(), "5".getBytes());

            // When
            try (RocksIterator it = db.newIterator()) {
                it.seekForPrev("a".getBytes());

                // Then — no key <= "a" exists
                assertThat(it.isValid()).isFalse();
                it.checkError();
            }
        }
    }

    @Test
    void seekForPrev_aboveAllKeys_positionsAtLastKey(@TempDir Path dir) {
        // Given
        try (Options dbOpts = Options.newOptions().setCreateIfMissing(true); var db = RocksDB.openReadWrite(dir, dbOpts)) {
            db.put("a".getBytes(), "1".getBytes());
            db.put("c".getBytes(), "3".getBytes());

            // When
            try (RocksIterator it = db.newIterator()) {
                it.seekForPrev("z".getBytes());

                // Then
                assertThat(it.isValid()).isTrue();
                assertThat(it.key()).isEqualTo("c".getBytes());
            }
        }
    }

    @Test
    void seekForPrev_withDirectByteBuffer(@TempDir Path dir) {
        // Given
        try (Options dbOpts = Options.newOptions().setCreateIfMissing(true); var db = RocksDB.openReadWrite(dir, dbOpts)) {
            db.put("a".getBytes(), "1".getBytes());
            db.put("c".getBytes(), "3".getBytes());

            // When
            ByteBuffer target = ByteBuffer.allocateDirect(1);
            target.put((byte) 'b').flip();
            try (RocksIterator it = db.newIterator()) {
                it.seekForPrev(target);

                // Then — "b" doesn't exist, should land on "a"
                assertThat(it.isValid()).isTrue();
                assertThat(it.key()).isEqualTo("a".getBytes());
            }
        }
    }

    @Test
    void seekForPrev_withMemorySegment(@TempDir Path dir) {
        // Given
        try (Options dbOpts = Options.newOptions().setCreateIfMissing(true); var db = RocksDB.openReadWrite(dir, dbOpts);
             var arena = Arena.ofConfined()) {
            db.put("a".getBytes(), "1".getBytes());
            db.put("c".getBytes(), "3".getBytes());

            // When
            MemorySegment target = arena.allocateFrom(ValueLayout.JAVA_BYTE, "b".getBytes());
            try (RocksIterator it = db.newIterator()) {
                it.seekForPrev(target);

                // Then — "b" doesn't exist, should land on "a"
                assertThat(it.isValid()).isTrue();
                assertThat(it.key()).isEqualTo("a".getBytes());
            }
        }
    }

    // -----------------------------------------------------------------------
    // ByteBuffer and MemorySegment seek variants
    // -----------------------------------------------------------------------

    @Test
    void seek_withDirectByteBuffer(@TempDir Path dir) {
        // Given
        try (Options dbOpts = Options.newOptions().setCreateIfMissing(true); var db = RocksDB.openReadWrite(dir, dbOpts)) {
            db.put("a".getBytes(), "1".getBytes());
            db.put("b".getBytes(), "2".getBytes());

            // When
            ByteBuffer target = ByteBuffer.allocateDirect(1);
            target.put((byte) 'b').flip();
            try (RocksIterator it = db.newIterator()) {
                it.seek(target);

                // Then
                assertThat(it.isValid()).isTrue();
                assertThat(it.key()).isEqualTo("b".getBytes());
            }
        }
    }

    @Test
    void seek_withMemorySegment(@TempDir Path dir) {
        // Given
        try (Options dbOpts = Options.newOptions().setCreateIfMissing(true); var db = RocksDB.openReadWrite(dir, dbOpts);
             var arena = Arena.ofConfined()) {
            db.put("a".getBytes(), "1".getBytes());
            db.put("c".getBytes(), "3".getBytes());
            MemorySegment target = arena.allocateFrom(ValueLayout.JAVA_BYTE, "b".getBytes());

            // When
            try (RocksIterator it = db.newIterator()) {
                it.seek(target);

                // Then — "b" doesn't exist, should land on "c"
                assertThat(it.isValid()).isTrue();
                assertThat(it.key()).isEqualTo("c".getBytes());
            }
        }
    }

    // -----------------------------------------------------------------------
    // key/value access tiers
    // -----------------------------------------------------------------------

    @Test
    void key_value_byteBuffer_variant(@TempDir Path dir) {
        // Given
        try (Options dbOpts = Options.newOptions().setCreateIfMissing(true); var db = RocksDB.openReadWrite(dir, dbOpts)) {
            db.put("hello".getBytes(), "world".getBytes());

            try (RocksIterator it = db.newIterator()) {
                it.seekToFirst();
                assertThat(it.isValid()).isTrue();

                // When — ByteBuffer key
                ByteBuffer keyBuf = ByteBuffer.allocateDirect(64);
                CopyResult keyResult = it.key(keyBuf);
                keyBuf.flip();
                byte[] keyBytes = new byte[keyBuf.remaining()];
                keyBuf.get(keyBytes);

                // When — ByteBuffer value
                ByteBuffer valBuf = ByteBuffer.allocateDirect(64);
                CopyResult valResult = it.value(valBuf);
                valBuf.flip();
                byte[] valBytes = new byte[valBuf.remaining()];
                valBuf.get(valBytes);

                // Then
                assertThat(keyResult).isEqualTo(CopyResult.Copied.INSTANCE);
                assertThat(keyBytes).isEqualTo("hello".getBytes());
                assertThat(valResult).isEqualTo(CopyResult.Copied.INSTANCE);
                assertThat(valBytes).isEqualTo("world".getBytes());
            }
        }
    }

    @Test
    void key_value_byteBuffer_leavesDstInFillMode_flipRequiredBeforeReading(@TempDir Path dir) {
        // Given — a reused/pooled buffer, as a connection pool would hand back: still at its
        // old limit (capacity) and carrying stale bytes past where the next copy will land,
        // unlike a freshly allocated buffer which starts zeroed
        try (Options dbOpts = Options.newOptions().setCreateIfMissing(true); var db = RocksDB.openReadWrite(dir, dbOpts)) {
            db.put("hi".getBytes(), "ok".getBytes());

            try (RocksIterator it = db.newIterator()) {
                it.seekToFirst();
                assertThat(it.isValid()).isTrue();

                ByteBuffer keyBuf = ByteBuffer.allocateDirect(64);
                for (int i = 0; i < keyBuf.capacity(); i++) {
                    keyBuf.put((byte) 0xFF);
                }
                keyBuf.clear(); // position=0, limit=capacity=64 — mimics a reused pool buffer

                // When
                CopyResult result = it.key(keyBuf);

                // Then — only position advances; limit is untouched (fill mode, matches
                // ReadableByteChannel#read, not rocksdbjni's auto-flipping equivalent)
                assertThat(result).isEqualTo(CopyResult.Copied.INSTANCE);
                assertThat(keyBuf.position()).isEqualTo(2);
                assertThat(keyBuf.limit()).isEqualTo(64);

                // When — the caller flips before reading, as CopyResult's contract requires
                keyBuf.flip();
                byte[] keyBytes = new byte[keyBuf.remaining()];
                keyBuf.get(keyBytes);

                // Then — exactly the copied key, none of the stale 0xFF tail bytes
                assertThat(keyBytes).isEqualTo("hi".getBytes());
            }
        }
    }

    @Test
    void key_value_byteBuffer_returnsNotEnoughCapacity_whenTooSmall(@TempDir Path dir) {
        // Given
        try (Options dbOpts = Options.newOptions().setCreateIfMissing(true); var db = RocksDB.openReadWrite(dir, dbOpts)) {
            db.put("hello".getBytes(), "world".getBytes());

            try (RocksIterator it = db.newIterator()) {
                it.seekToFirst();
                assertThat(it.isValid()).isTrue();

                ByteBuffer keyBuf = ByteBuffer.allocateDirect(2);
                keyBuf.put((byte) 'X').put((byte) 'X').clear();
                ByteBuffer valBuf = ByteBuffer.allocateDirect(2);
                valBuf.put((byte) 'X').put((byte) 'X').clear();

                // When
                CopyResult keyResult = it.key(keyBuf);
                CopyResult valResult = it.value(valBuf);

                // Then
                assertThat(keyResult).isEqualTo(new CopyResult.NotEnoughCapacity(5));
                assertThat(keyBuf.position()).isZero();
                assertThat(keyBuf.get(0)).isEqualTo((byte) 'X');
                assertThat(keyBuf.get(1)).isEqualTo((byte) 'X');
                assertThat(valResult).isEqualTo(new CopyResult.NotEnoughCapacity(5));
                assertThat(valBuf.position()).isZero();
                assertThat(valBuf.get(0)).isEqualTo((byte) 'X');
                assertThat(valBuf.get(1)).isEqualTo((byte) 'X');
            }
        }
    }

    @Test
    void key_value_byteBuffer_exactFit_copiesAndAdvancesPosition(@TempDir Path dir) {
        // Given
        try (Options dbOpts = Options.newOptions().setCreateIfMissing(true); var db = RocksDB.openReadWrite(dir, dbOpts)) {
            db.put("hello".getBytes(), "world".getBytes());

            try (RocksIterator it = db.newIterator()) {
                it.seekToFirst();
                ByteBuffer keyBuf = ByteBuffer.allocateDirect(5);
                ByteBuffer valBuf = ByteBuffer.allocateDirect(5);

                // When
                CopyResult keyResult = it.key(keyBuf);
                CopyResult valResult = it.value(valBuf);

                // Then — capacity == length is not "not enough capacity"
                assertThat(keyResult).isNotInstanceOf(CopyResult.NotEnoughCapacity.class);
                assertThat(valResult).isNotInstanceOf(CopyResult.NotEnoughCapacity.class);
                assertThat(keyBuf.position()).isEqualTo(5);
                assertThat(valBuf.position()).isEqualTo(5);
            }
        }
    }

    // -----------------------------------------------------------------------
    // Empty database
    // -----------------------------------------------------------------------

    @Test
    void seekToFirst_onEmptyDb_isInvalid(@TempDir Path dir) {
        // Given
        try (Options dbOpts = Options.newOptions().setCreateIfMissing(true); var db = RocksDB.openReadWrite(dir, dbOpts)) {

            // When
            try (RocksIterator it = db.newIterator()) {
                it.seekToFirst();

                // Then
                assertThat(it.isValid()).isFalse();
                it.checkError();
            }
        }
    }

    // -----------------------------------------------------------------------
    // Custom ReadOptions
    // -----------------------------------------------------------------------

    @Test
    void newIterator_withReadOptions(@TempDir Path dir) {
        // Given
        try (Options dbOpts = Options.newOptions().setCreateIfMissing(true); var db = RocksDB.openReadWrite(dir, dbOpts);
             var readOptions = ReadOptions.newReadOptions()) {
            db.put("x".getBytes(), "y".getBytes());

            // When
            try (RocksIterator it = db.newIterator(readOptions)) {
                it.seekToFirst();

                // Then
                assertThat(it.isValid()).isTrue();
                assertThat(it.key()).isEqualTo("x".getBytes());
                assertThat(it.value()).isEqualTo("y".getBytes());
            }
        }
    }

    // -----------------------------------------------------------------------
    // status()
    // -----------------------------------------------------------------------

    @Test
    void error_returnsEmptyWhenNoError(@TempDir Path dir) {
        // Given
        try (Options dbOpts = Options.newOptions().setCreateIfMissing(true); var db = RocksDB.openReadWrite(dir, dbOpts)) {
            db.put("k".getBytes(), "v".getBytes());

            try (RocksIterator it = db.newIterator()) {
                it.seekToFirst();

                // When
                var result = it.error();

                // Then
                assertThat(result).isEmpty();
            }
        }
    }

    @Test
    void error_returnsEmptyAfterFullIteration(@TempDir Path dir) {
        // Given
        try (Options dbOpts = Options.newOptions().setCreateIfMissing(true); var db = RocksDB.openReadWrite(dir, dbOpts)) {
            db.put("a".getBytes(), "1".getBytes());
            db.put("b".getBytes(), "2".getBytes());

            try (RocksIterator it = db.newIterator()) {
                for (it.seekToFirst(); it.isValid(); it.next()) {
                    // consume all entries
                }

                // When
                var result = it.error();

                // Then
                assertThat(result).isEmpty();
            }
        }
    }

    // -----------------------------------------------------------------------
    // refresh()
    // -----------------------------------------------------------------------

    @Test
    void refresh_notCalled_doesNotSeeWritesMadeAfterIteratorCreation(@TempDir Path dir) {
        // Given
        try (Options dbOpts = Options.newOptions().setCreateIfMissing(true); var db = RocksDB.openReadWrite(dir, dbOpts)) {
            db.put("a".getBytes(), "1".getBytes());

            try (RocksIterator it = db.newIterator()) {
                db.put("b".getBytes(), "2".getBytes());

                // When
                it.seek("b".getBytes());

                // Then — iterator still reflects the state at creation time
                assertThat(it.isValid()).isFalse();
            }
        }
    }

    @Test
    void refresh_seesWritesMadeAfterIteratorCreation(@TempDir Path dir) {
        // Given
        try (Options dbOpts = Options.newOptions().setCreateIfMissing(true); var db = RocksDB.openReadWrite(dir, dbOpts)) {
            db.put("a".getBytes(), "1".getBytes());

            try (RocksIterator it = db.newIterator()) {
                db.put("b".getBytes(), "2".getBytes());

                // When
                it.refresh();
                it.seek("b".getBytes());

                // Then
                assertThat(it.isValid()).isTrue();
                assertThat(it.key()).isEqualTo("b".getBytes());
                assertThat(it.value()).isEqualTo("2".getBytes());
            }
        }
    }

    @Test
    void refresh_seesDeletesMadeAfterIteratorCreation(@TempDir Path dir) {
        // Given
        try (Options dbOpts = Options.newOptions().setCreateIfMissing(true); var db = RocksDB.openReadWrite(dir, dbOpts)) {
            db.put("a".getBytes(), "1".getBytes());
            db.put("b".getBytes(), "2".getBytes());

            try (RocksIterator it = db.newIterator()) {
                db.delete("b".getBytes());

                // When
                it.refresh();
                it.seek("b".getBytes());

                // Then — "b" is gone, seek lands past it (nothing left)
                assertThat(it.isValid()).isFalse();
            }
        }
    }

    @Test
    void refresh_alwaysInvalidatesIterator_requiresReseek(@TempDir Path dir) {
        // Given — matches Iterator::Refresh()'s documented contract (iterator_base.h):
        // the iterator is invalidated by the call itself, independent of whether the DB
        // changed or whether the previously-current key still exists.
        try (Options dbOpts = Options.newOptions().setCreateIfMissing(true); var db = RocksDB.openReadWrite(dir, dbOpts)) {
            db.put("k".getBytes(), "v".getBytes());

            try (RocksIterator it = db.newIterator()) {
                it.seekToFirst();
                assertThat(it.isValid()).isTrue();

                // When
                it.refresh();

                // Then
                assertThat(it.isValid()).isFalse();
                it.checkError();

                it.seekToFirst();
                assertThat(it.isValid()).isTrue();
                assertThat(it.key()).isEqualTo("k".getBytes());
            }
        }
    }

    // -----------------------------------------------------------------------
    // key/value — scoped zero-copy (Mapper)
    // -----------------------------------------------------------------------

    @Test
    void key_value_zeroCopy_returnsCurrentPosition(@TempDir Path dir) {
        // Given
        try (Options dbOpts = Options.newOptions().setCreateIfMissing(true); var db = RocksDB.openReadWrite(dir, dbOpts)) {
            db.put("k".getBytes(), "v".getBytes());

            try (RocksIterator it = db.newIterator()) {
                it.seekToFirst();
                assertThat(it.isValid()).isTrue();

                // When
                var key = it.key(seg -> seg.toArray(ValueLayout.JAVA_BYTE));
                var value = it.value(seg -> seg.toArray(ValueLayout.JAVA_BYTE));

                // Then
                assertThat(key).isEqualTo("k".getBytes());
                assertThat(value).isEqualTo("v".getBytes());
            }
        }
    }

    @Test
    void key_zeroCopy_segmentUsedAfterReturn_throwsIllegalStateException(@TempDir Path dir) {
        // Given
        try (Options dbOpts = Options.newOptions().setCreateIfMissing(true); var db = RocksDB.openReadWrite(dir, dbOpts)) {
            db.put("k".getBytes(), "v".getBytes());

            try (RocksIterator it = db.newIterator()) {
                it.seekToFirst();
                assertThat(it.isValid()).isTrue();
                MemorySegment[] escaped = new MemorySegment[1];

                // When — smuggle the view out via a captured array, then use it after return
                it.key(value -> escaped[0] = value);

                // Then
                assertThatThrownBy(() -> escaped[0].get(ValueLayout.JAVA_BYTE, 0))
                        .isInstanceOf(IllegalStateException.class);
            }
        }
    }

    @Test
    void key_zeroCopy_staysCorrectAcrossNavigation_insteadOfSilentlyGoingStale(@TempDir Path dir) {
        // Given — the exact bug the scoped API prevents: a raw MemorySegment read held
        // past next() would silently start reporting the new position's bytes with no error.
        try (Options dbOpts = Options.newOptions().setCreateIfMissing(true); var db = RocksDB.openReadWrite(dir, dbOpts)) {
            db.put("a".getBytes(), "1".getBytes());
            db.put("b".getBytes(), "2".getBytes());

            try (RocksIterator it = db.newIterator()) {
                it.seekToFirst();

                // When
                var firstKey = it.key(value -> value.toArray(ValueLayout.JAVA_BYTE));
                it.next();
                var secondKey = it.key(value -> value.toArray(ValueLayout.JAVA_BYTE));

                // Then
                assertThat(firstKey).isEqualTo("a".getBytes());
                assertThat(secondKey).isEqualTo("b".getBytes());
            }
        }
    }

    @Test
    void key_zeroCopy_mapperReturnsNull_throwsNullPointerException(@TempDir Path dir) {
        // Given
        try (Options dbOpts = Options.newOptions().setCreateIfMissing(true); var db = RocksDB.openReadWrite(dir, dbOpts)) {
            db.put("k".getBytes(), "v".getBytes());

            try (RocksIterator it = db.newIterator()) {
                it.seekToFirst();
                assertThat(it.isValid()).isTrue();

                // When / Then
                assertThatThrownBy(() -> it.key(value -> null))
                        .isInstanceOf(NullPointerException.class);
            }
        }
    }

    @Test
    void value_zeroCopy_mapperReturnsNull_throwsNullPointerException(@TempDir Path dir) {
        // Given
        try (Options dbOpts = Options.newOptions().setCreateIfMissing(true); var db = RocksDB.openReadWrite(dir, dbOpts)) {
            db.put("k".getBytes(), "v".getBytes());

            try (RocksIterator it = db.newIterator()) {
                it.seekToFirst();
                assertThat(it.isValid()).isTrue();

                // When / Then
                assertThatThrownBy(() -> it.value(value -> null))
                        .isInstanceOf(NullPointerException.class);
            }
        }
    }

    // -----------------------------------------------------------------------
    // Lifecycle — closing the owning DB before the iterator
    // -----------------------------------------------------------------------

    @Test
    void closingDbFirst_closesStillOpenIteratorAutomatically(@TempDir Path dir) {
        // Given — an iterator left open when its owning DB is closed
        Options opts = Options.newOptions().setCreateIfMissing(true);
        ReadWriteDB db = RocksDB.openReadWrite(dir, opts);
        opts.close();
        db.put("k".getBytes(), "v".getBytes());
        RocksIterator it = db.newIterator();
        it.seekToFirst();

        // When
        db.close();

        // Then — the DB closed the still-registered iterator itself before freeing its own
        // native handle, so touching the iterator now throws a clean IllegalStateException
        // instead of reading through a dangling rocksdb_iterator_t*
        assertThatThrownBy(it::isValid).isInstanceOf(IllegalStateException.class);
        it.close(); // no-op: already closed by the DB, must not double-free
    }

    @Test
    void closingIteratorFirst_unregistersFromOwningDb(@TempDir Path dir) {
        // Given — the ordinary order: iterator closed before its owning DB
        try (Options dbOpts = Options.newOptions().setCreateIfMissing(true); var db = RocksDB.openReadWrite(dir, dbOpts)) {
            db.put("k".getBytes(), "v".getBytes());
            RocksIterator it = db.newIterator();
            it.seekToFirst();
            it.close();

            // When — db.close() at the end of this try-with-resources must not attempt to
            // close the already-closed iterator again (it unregistered itself above)

            // Then — no exception from db.close()
            assertThatThrownBy(it::isValid).isInstanceOf(IllegalStateException.class);
        }
    }

    // -----------------------------------------------------------------------
    // stream(Mapper, Mapper)
    // -----------------------------------------------------------------------

    @Test
    void stream_mapsAllEntriesInOrder(@TempDir Path dir) {
        // Given
        try (Options dbOpts = Options.newOptions().setCreateIfMissing(true); var db = RocksDB.openReadWrite(dir, dbOpts)) {
            db.put("b".getBytes(), "2".getBytes());
            db.put("a".getBytes(), "1".getBytes());
            db.put("c".getBytes(), "3".getBytes());

            // When
            List<KeyValue<String, String>> entries;
            try (RocksIterator it = db.newIterator()) {
                it.seekToFirst();
                try (var stream = it.stream(RocksIteratorTest::toUtf8String, RocksIteratorTest::toUtf8String)) {
                    entries = stream.toList();
                }
            }

            // Then
            assertThat(entries).containsExactly(
                    new KeyValue<>("a", "1"),
                    new KeyValue<>("b", "2"),
                    new KeyValue<>("c", "3"));
        }
    }

    @Test
    void stream_onEmptyDb_producesEmptyStream(@TempDir Path dir) {
        // Given
        try (Options dbOpts = Options.newOptions().setCreateIfMissing(true); var db = RocksDB.openReadWrite(dir, dbOpts)) {

            // When
            List<KeyValue<String, String>> entries;
            try (RocksIterator it = db.newIterator()) {
                it.seekToFirst();
                try (var stream = it.stream(RocksIteratorTest::toUtf8String, RocksIteratorTest::toUtf8String)) {
                    entries = stream.toList();
                }
            }

            // Then
            assertThat(entries).isEmpty();
        }
    }

    @Test
    void stream_closingStream_doesNotCloseUnderlyingIterator(@TempDir Path dir) {
        // Given
        try (Options dbOpts = Options.newOptions().setCreateIfMissing(true); var db = RocksDB.openReadWrite(dir, dbOpts)) {
            db.put("k".getBytes(), "v".getBytes());
            try (RocksIterator it = db.newIterator()) {
                it.seekToFirst();

                // When
                try (var stream = it.stream(RocksIteratorTest::toUtf8String, RocksIteratorTest::toUtf8String)) {
                    stream.toList();
                }

                // Then — the stream's close() did not propagate to the iterator, so it is still usable
                assertThat(it.isValid()).isFalse();
            }
        }
    }

    @Test
    void stream_earlyTermination_leavesIteratorOpenAndPositioned(@TempDir Path dir) {
        // Given
        try (Options dbOpts = Options.newOptions().setCreateIfMissing(true); var db = RocksDB.openReadWrite(dir, dbOpts)) {
            db.put("a".getBytes(), "1".getBytes());
            db.put("b".getBytes(), "2".getBytes());
            db.put("c".getBytes(), "3".getBytes());
            try (RocksIterator it = db.newIterator()) {
                it.seekToFirst();

                // When — abandon the stream after the first element instead of draining it
                List<KeyValue<String, String>> firstEntry;
                try (var stream = it.stream(RocksIteratorTest::toUtf8String, RocksIteratorTest::toUtf8String)) {
                    firstEntry = stream.limit(1).toList();
                }

                // Then — the iterator is still open and sitting right where the stream left it,
                // so plain navigation can pick up where the stream stopped
                assertThat(firstEntry).containsExactly(new KeyValue<>("a", "1"));
                assertThat(it.isValid()).isTrue();
                assertThat(new String(it.key())).isEqualTo("b");
            }
        }
    }

    @Test
    void stream_afterSeek_canBeRestreamedFromANewPosition(@TempDir Path dir) {
        // Given
        try (Options dbOpts = Options.newOptions().setCreateIfMissing(true); var db = RocksDB.openReadWrite(dir, dbOpts)) {
            db.put("a".getBytes(), "1".getBytes());
            db.put("b".getBytes(), "2".getBytes());
            db.put("c".getBytes(), "3".getBytes());
            try (RocksIterator it = db.newIterator()) {

                // When — stream the whole range, then reseek and stream again on the same handle
                it.seekToFirst();
                List<KeyValue<String, String>> fullScan;
                try (var stream = it.stream(RocksIteratorTest::toUtf8String, RocksIteratorTest::toUtf8String)) {
                    fullScan = stream.toList();
                }

                it.seek("b".getBytes());
                List<KeyValue<String, String>> fromB;
                try (var stream = it.stream(RocksIteratorTest::toUtf8String, RocksIteratorTest::toUtf8String)) {
                    fromB = stream.toList();
                }

                // Then
                assertThat(fullScan).containsExactly(
                        new KeyValue<>("a", "1"),
                        new KeyValue<>("b", "2"),
                        new KeyValue<>("c", "3"));
                assertThat(fromB).containsExactly(
                        new KeyValue<>("b", "2"),
                        new KeyValue<>("c", "3"));
            }
        }
    }

    @Test
    void stream_keyMapperReturnsNull_throwsNullPointerException(@TempDir Path dir) {
        // Given
        try (Options dbOpts = Options.newOptions().setCreateIfMissing(true); var db = RocksDB.openReadWrite(dir, dbOpts)) {
            db.put("k".getBytes(), "v".getBytes());

            // When / Then
            try (RocksIterator it = db.newIterator()) {
                it.seekToFirst();
                try (var stream = it.stream(value -> null, RocksIteratorTest::toUtf8String)) {
                    assertThatThrownBy(stream::toList).isInstanceOf(NullPointerException.class);
                }
            }
        }
    }

    private static String toUtf8String(MemorySegment segment) {
        return new String(segment.toArray(ValueLayout.JAVA_BYTE), StandardCharsets.UTF_8);
    }
}
