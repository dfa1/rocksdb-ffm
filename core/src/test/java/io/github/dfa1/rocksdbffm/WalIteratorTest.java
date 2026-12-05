package io.github.dfa1.rocksdbffm;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class WalIteratorTest {

    @Test
    void getLatestSequenceNumber_advancesAfterWrites(@TempDir Path dir) {
        // Given
        try (Options dbOpts = Options.newOptions().setCreateIfMissing(true); var db = RocksDB.openReadWrite(dir, dbOpts)) {
            SequenceNumber before = db.getLatestSequenceNumber();

            // When
            db.put("k".getBytes(), "v".getBytes());
            SequenceNumber after = db.getLatestSequenceNumber();

            // Then
            assertThat(after.isAfter(before)).isTrue();
        }
    }

    @Test
    void getUpdatesSince_yieldsWrittenBatches(@TempDir Path dir) {
        // Given
        try (Options dbOpts = Options.newOptions().setCreateIfMissing(true); var db = RocksDB.openReadWrite(dir, dbOpts)) {
            SequenceNumber start = db.getLatestSequenceNumber();
            db.put("a".getBytes(), "1".getBytes());
            db.put("b".getBytes(), "2".getBytes());
            db.put("c".getBytes(), "3".getBytes());

            // When
            List<SequenceNumber> seqs = new ArrayList<>();
            try (WalIterator it = db.getUpdatesSince(start)) {
                for (; it.isValid(); it.next()) {
                    try (WalBatchResult result = it.getBatch()) {
                        seqs.add(result.sequenceNumber());
                    }
                }
                it.checkStatus();
            }

            // Then
            assertThat(seqs).hasSize(3);
            // sequence numbers must be strictly increasing
            for (int i = 1; i < seqs.size(); i++) {
                assertThat(seqs.get(i).isAfter(seqs.get(i - 1))).isTrue();
            }
        }
    }

    @Test
    void getUpdatesSince_batchContainsExpectedCount(@TempDir Path dir) {
        // Given
        try (Options dbOpts = Options.newOptions().setCreateIfMissing(true); var db = RocksDB.openReadWrite(dir, dbOpts)) {
            SequenceNumber start = db.getLatestSequenceNumber();

            WriteBatch batch = WriteBatch.create();
            batch.put("x".getBytes(), "1".getBytes());
            batch.put("y".getBytes(), "2".getBytes());
            db.write(batch);
            batch.close();

            // When
            int count = 0;
            try (WalIterator it = db.getUpdatesSince(start)) {
                for (; it.isValid(); it.next()) {
                    try (WalBatchResult result = it.getBatch()) {
                        count += result.writeBatch().count();
                    }
                }
                it.checkStatus();
            }

            // Then
            assertThat(count).isEqualTo(2);
        }
    }

    @Test
    void getUpdatesSince_emptyWhenNoWritesAfterSequence(@TempDir Path dir) {
        // Given
        try (Options dbOpts = Options.newOptions().setCreateIfMissing(true); var db = RocksDB.openReadWrite(dir, dbOpts)) {
            db.put("k".getBytes(), "v".getBytes());
            SequenceNumber after = db.getLatestSequenceNumber();

            // When
            try (WalIterator it = db.getUpdatesSince(after)) {
                // Move past any batch at exactly `after`, then check exhausted
                while (it.isValid()) {
                    try (var _ = it.getBatch()) {
                        // consume
                    }
                    it.next();
                }
                it.checkStatus();

                // Then
                assertThat(it.isValid()).isFalse();
            }
        }
    }

    @Test
    void getBatch_onFreshEmptyDb_throwsInsteadOfCrashing(@TempDir Path dir) {
        // Given — a brand-new DB with no writes at all: the WAL iterator never finds a
        // batch to seek to, so isValid() is false from construction. RocksDB's C API
        // (rocksdb_wal_iter_get_batch) would otherwise dereference a null internal
        // pointer in this state and crash the JVM instead of raising a Java exception.
        try (Options dbOpts = Options.newOptions().setCreateIfMissing(true); var db = RocksDB.openReadWrite(dir, dbOpts);
             WalIterator it = db.getUpdatesSince(SequenceNumber.of(0))) {

            // When / Then
            assertThat(it.isValid()).isFalse();
            assertThatThrownBy(it::getBatch).isInstanceOf(IllegalStateException.class);
        }
    }

    @Test
    void isValid_afterExhaustingViaFixedCount_reportsFalse(@TempDir Path dir) {
        // Given — a single write, so getUpdatesSince returns an iterator already positioned
        // on that one and only batch. Exhaustion is driven by a *known, fixed* next() count
        // (1), never by looping on isValid() itself — if isValid() were broken to always
        // return true, a loop keyed on it (like getUpdatesSince_emptyWhenNoWritesAfterSequence
        // above) would just spin/crash forever instead of reaching a clean assertion failure.
        try (Options dbOpts = Options.newOptions().setCreateIfMissing(true); var db = RocksDB.openReadWrite(dir, dbOpts)) {
            SequenceNumber start = db.getLatestSequenceNumber();
            db.put("k".getBytes(), "v".getBytes());

            try (WalIterator it = db.getUpdatesSince(start)) {
                assertThat(it.isValid()).isTrue();
                try (var _ = it.getBatch()) {
                    // consume the one batch
                }
                it.next();

                // When / Then
                assertThat(it.isValid()).isFalse();
                assertThatThrownBy(it::getBatch).isInstanceOf(IllegalStateException.class);
            }
        }
    }

    @Test
    void getBatch_calledTwiceWithoutNext_throwsInsteadOfCrashing(@TempDir Path dir) {
        // Given — rocksdb_wal_iter_get_batch is only safe to call once per position; a second
        // call before next() moves the iterator on segfaults inside RocksDB's own WriteBatch
        // move-assignment instead of raising a Java exception
        try (Options dbOpts = Options.newOptions().setCreateIfMissing(true); var db = RocksDB.openReadWrite(dir, dbOpts)) {
            SequenceNumber start = db.getLatestSequenceNumber();
            db.put("a".getBytes(), "1".getBytes());
            db.put("b".getBytes(), "2".getBytes());

            try (WalIterator it = db.getUpdatesSince(start)) {
                try (var _ = it.getBatch()) {
                    // consume
                }

                // When / Then
                assertThatThrownBy(it::getBatch).isInstanceOf(IllegalStateException.class);

                // And — next() clears the guard, so getBatch() works again at the new position
                it.next();
                try (var second = it.getBatch()) {
                    assertThat(second.sequenceNumber().isAfter(start)).isTrue();
                }
            }
        }
    }

    @Test
    void walIterator_isClosedSafely(@TempDir Path dir) {
        // Given
        try (Options dbOpts = Options.newOptions().setCreateIfMissing(true); var db = RocksDB.openReadWrite(dir, dbOpts)) {
            db.put("k".getBytes(), "v".getBytes());
            SequenceNumber start = SequenceNumber.of(0);
            WalIterator it = db.getUpdatesSince(start);
            it.close();

            // When
            ThrowingCallable secondClose = it::close;

            // Then — double close must not crash
            assertThatCode(secondClose).doesNotThrowAnyException();
        }
    }

    // -----------------------------------------------------------------------
    // blob files — WAL iteration (gained via RocksDBWriteOperations)
    // -----------------------------------------------------------------------

    @Test
    void getUpdatesSince_blobDb_yieldsWrittenBatches(@TempDir Path dir) {
        // Given
        try (Options dbOpts = Options.newOptions().setCreateIfMissing(true).setEnableBlobFiles(true); var db = RocksDB.openReadWrite(dir, dbOpts)) {
            SequenceNumber start = db.getLatestSequenceNumber();
            db.put("a".getBytes(), "1".getBytes());
            db.put("b".getBytes(), "2".getBytes());

            // When
            List<SequenceNumber> seqs = new ArrayList<>();
            try (WalIterator it = db.getUpdatesSince(start)) {
                for (; it.isValid(); it.next()) {
                    try (WalBatchResult result = it.getBatch()) {
                        seqs.add(result.sequenceNumber());
                    }
                }
                it.checkStatus();
            }

            // Then
            assertThat(seqs).hasSize(2);
        }
    }
}
