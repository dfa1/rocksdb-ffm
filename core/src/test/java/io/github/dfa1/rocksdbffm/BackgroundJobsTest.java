package io.github.dfa1.rocksdbffm;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNoException;
import static org.assertj.core.api.Assertions.catchThrowable;

class BackgroundJobsTest {

    // -----------------------------------------------------------------------
    // cancelAllBackgroundWork
    // -----------------------------------------------------------------------

    @Test
    void cancelAllBackgroundWork_noWait_doesNotThrow(@TempDir Path dir) {
        // Given
        try (Options dbOpts = Options.newOptions().setCreateIfMissing(true); var db = RocksDB.openReadWrite(dir, dbOpts)) {
            db.put("k".getBytes(), "v".getBytes());

            // When
            assertThatNoException().isThrownBy(() -> db.cancelAllBackgroundWork(false));

            // Then — no exception
        }
    }

    @Test
    void cancelAllBackgroundWork_wait_doesNotThrow(@TempDir Path dir) {
        // Given
        try (Options dbOpts = Options.newOptions().setCreateIfMissing(true); var db = RocksDB.openReadWrite(dir, dbOpts)) {
            db.put("k".getBytes(), "v".getBytes());

            // When
            assertThatNoException().isThrownBy(() -> db.cancelAllBackgroundWork(true));

            // Then — no exception
        }
    }

    // -----------------------------------------------------------------------
    // disableManualCompaction / enableManualCompaction
    // -----------------------------------------------------------------------

    @Test
    void disableAndEnableManualCompaction_doesNotThrow(@TempDir Path dir) {
        // Given
        try (Options dbOpts = Options.newOptions().setCreateIfMissing(true); var db = RocksDB.openReadWrite(dir, dbOpts)) {

            // When
            assertThatNoException().isThrownBy(() -> {
                db.disableManualCompaction();
                db.enableManualCompaction();
            });

            // Then — no exception
        }
    }

    @Test
    void disableManualCompaction_doesNotPreventReads(@TempDir Path dir) {
        // Given
        try (Options dbOpts = Options.newOptions().setCreateIfMissing(true); var db = RocksDB.openReadWrite(dir, dbOpts)) {
            db.put("k".getBytes(), "v".getBytes());
            db.disableManualCompaction();

            // When
            byte[] result = db.get("k".getBytes());

            // Then
            assertThat(result).isEqualTo("v".getBytes());

            db.enableManualCompaction();
        }
    }

    // -----------------------------------------------------------------------
    // waitForCompact
    // -----------------------------------------------------------------------

    @Test
    void waitForCompact_defaultOptions_doesNotThrow(@TempDir Path dir) {
        // Given
        try (Options dbOpts = Options.newOptions().setCreateIfMissing(true); var db = RocksDB.openReadWrite(dir, dbOpts);
             var opts = WaitForCompactOptions.create()) {

            db.put("k".getBytes(), "v".getBytes());

            // When
            assertThatNoException().isThrownBy(() -> db.waitForCompact(opts));

            // Then — no exception
        }
    }

    @Test
    void waitForCompact_withFlush_doesNotThrow(@TempDir Path dir) {
        // Given
        try (Options dbOpts = Options.newOptions().setCreateIfMissing(true); var db = RocksDB.openReadWrite(dir, dbOpts);
             var opts = WaitForCompactOptions.create().setFlush(true)) {

            db.put("k".getBytes(), "v".getBytes());

            // When
            assertThatNoException().isThrownBy(() -> db.waitForCompact(opts));

            // Then — no exception
        }
    }

    @Test
    void waitForCompact_withTimeout_doesNotThrow(@TempDir Path dir) {
        // Given
        try (Options dbOpts = Options.newOptions().setCreateIfMissing(true); var db = RocksDB.openReadWrite(dir, dbOpts);
             var opts = WaitForCompactOptions.create().setTimeout(Duration.ofSeconds(5))) {

            db.put("k".getBytes(), "v".getBytes());

            // When
            assertThatNoException().isThrownBy(() -> db.waitForCompact(opts));

            // Then — no exception
        }
    }

    // -----------------------------------------------------------------------
    // blob files — cancelAllBackgroundWork / manual compaction / waitForCompact
    // (gained via RocksDBWriteOperations)
    // -----------------------------------------------------------------------

    @Test
    void cancelAllBackgroundWork_blobDb_doesNotThrow(@TempDir Path dir) {
        // Given
        try (Options dbOpts = Options.newOptions().setCreateIfMissing(true).setEnableBlobFiles(true); var db = RocksDB.openReadWrite(dir, dbOpts)) {
            db.put("k".getBytes(), "v".getBytes());

            // When
            assertThatNoException().isThrownBy(() -> db.cancelAllBackgroundWork(false));

            // Then — no exception
        }
    }

    @Test
    void disableAndEnableManualCompaction_blobDb_doesNotThrow(@TempDir Path dir) {
        // Given
        try (Options dbOpts = Options.newOptions().setCreateIfMissing(true).setEnableBlobFiles(true); var db = RocksDB.openReadWrite(dir, dbOpts)) {

            // When
            assertThatNoException().isThrownBy(() -> {
                db.disableManualCompaction();
                db.enableManualCompaction();
            });

            // Then — no exception
        }
    }

    @Test
    void waitForCompact_blobDb_defaultOptions_doesNotThrow(@TempDir Path dir) {
        // Given
        try (Options dbOpts = Options.newOptions().setCreateIfMissing(true).setEnableBlobFiles(true); var db = RocksDB.openReadWrite(dir, dbOpts);
             var opts = WaitForCompactOptions.create()) {
            db.put("k".getBytes(), "v".getBytes());

            // When
            assertThatNoException().isThrownBy(() -> db.waitForCompact(opts));

            // Then — no exception
        }
    }

    // -----------------------------------------------------------------------
    // WaitForCompactOptions round-trips
    // -----------------------------------------------------------------------

    @Test
    void waitForCompactOptions_abortOnPause_roundTrips() {
        // Given
        try (var opts = WaitForCompactOptions.create()) {
            assertThat(opts.isAbortOnPause()).isFalse();

            // When
            opts.setAbortOnPause(true);

            // Then
            assertThat(opts.isAbortOnPause()).isTrue();

            // When
            opts.setAbortOnPause(false);

            // Then
            assertThat(opts.isAbortOnPause()).isFalse();
        }
    }

    @Test
    void waitForCompactOptions_flush_roundTrips() {
        // Given
        try (var opts = WaitForCompactOptions.create()) {
            assertThat(opts.isFlush()).isFalse();

            // When
            opts.setFlush(true);

            // Then
            assertThat(opts.isFlush()).isTrue();
        }
    }

    @Test
    void waitForCompactOptions_closeDb_roundTrips() {
        // Given
        try (var opts = WaitForCompactOptions.create()) {
            assertThat(opts.isCloseDb()).isFalse();

            // When
            opts.setCloseDb(true);

            // Then
            assertThat(opts.isCloseDb()).isTrue();
        }
    }

    @Test
    void waitForCompactOptions_timeout_roundTrips() {
        // Given
        try (var opts = WaitForCompactOptions.create()) {
            assertThat(opts.getTimeout()).isEqualTo(Duration.ZERO);

            // When
            opts.setTimeout(Duration.ofSeconds(10));

            // Then
            assertThat(opts.getTimeout()).isEqualTo(Duration.ofSeconds(10));
        }
    }

    @Test
    void waitForCompactOptions_timeout_null_throwsNullPointerException() {
        // Given
        try (var opts = WaitForCompactOptions.create()) {

            // When
            var thrown = catchThrowable(() -> opts.setTimeout(null));

            // Then
            assertThat(thrown).isInstanceOf(NullPointerException.class);
        }
    }

    @Test
    void waitForCompactOptions_timeout_negative_throwsIllegalArgumentException() {
        // Given
        try (var opts = WaitForCompactOptions.create()) {

            // When
            var thrown = catchThrowable(() -> opts.setTimeout(Duration.ofSeconds(-1)));

            // Then
            assertThat(thrown).isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Test
    void waitForCompactOptions_timeout_hugeDuration_roundTrips() {
        // Given
        var huge = Duration.ofDays(365L * 1000);
        try (var opts = WaitForCompactOptions.create()) {

            // When
            opts.setTimeout(huge);
            var result = opts.getTimeout();

            // Then
            assertThat(result).isEqualTo(huge);
        }
    }

    @Test
    void waitForCompactOptions_timeout_zero_roundTrips() {
        // Given
        try (var opts = WaitForCompactOptions.create().setTimeout(Duration.ofSeconds(10))) {

            // When
            opts.setTimeout(Duration.ZERO);
            var result = opts.getTimeout();

            // Then
            assertThat(result).isEqualTo(Duration.ZERO);
        }
    }

    @Test
    void waitForCompactOptions_chaining_setsAllFields() {
        // Given / When
        try (var opts = WaitForCompactOptions.create()
                .setAbortOnPause(true)
                .setFlush(true)
                .setCloseDb(false)
                .setTimeout(Duration.ofMillis(500))) {

            // Then
            assertThat(opts.isAbortOnPause()).isTrue();
            assertThat(opts.isFlush()).isTrue();
            assertThat(opts.isCloseDb()).isFalse();
            assertThat(opts.getTimeout()).isEqualTo(Duration.ofMillis(500));
        }
    }
}
