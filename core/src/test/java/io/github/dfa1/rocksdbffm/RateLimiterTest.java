package io.github.dfa1.rocksdbffm;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RateLimiterTest {

    @Test
    void create_withDefaultRefillAndFairness(@TempDir Path dir) {
        // Given
        try (var sut = RateLimiter.create(MemorySize.ofMB(100));
             var opts = Options.newOptions().setCreateIfMissing(true).setRateLimiter(sut);
             var db = RocksDB.openReadWrite(dir, opts)) {

            // When
            db.put("k".getBytes(), "v".getBytes());

            // Then — DB opens and accepts writes with the limiter attached
            assertThat(db.get("k".getBytes())).isEqualTo("v".getBytes());
        }
    }

    @Test
    void create_withExplicitRefillAndFairness(@TempDir Path dir) {
        // Given
        try (var sut = RateLimiter.create(MemorySize.ofMB(100), Duration.ofMillis(50), 5);
             var opts = Options.newOptions().setCreateIfMissing(true).setRateLimiter(sut);
             var db = RocksDB.openReadWrite(dir, opts)) {

            // When / Then — DB opens successfully with the limiter attached
            assertThat(db).isNotNull();
        }
    }

    @Test
    void createAutoTuned_withDefaultRefillAndFairness(@TempDir Path dir) {
        // Given
        try (var sut = RateLimiter.createAutoTuned(MemorySize.ofMB(100));
             var opts = Options.newOptions().setCreateIfMissing(true).setRateLimiter(sut);
             var db = RocksDB.openReadWrite(dir, opts)) {

            // When / Then
            assertThat(db).isNotNull();
        }
    }

    @Test
    void createAutoTuned_withExplicitRefillAndFairness(@TempDir Path dir) {
        // Given
        try (var sut = RateLimiter.createAutoTuned(MemorySize.ofMB(100), Duration.ofMillis(100), 10);
             var opts = Options.newOptions().setCreateIfMissing(true).setRateLimiter(sut);
             var db = RocksDB.openReadWrite(dir, opts)) {

            // When / Then
            assertThat(db).isNotNull();
        }
    }

    @Test
    void createWithMode_readsOnly(@TempDir Path dir) {
        // Given
        try (var sut = RateLimiter.createWithMode(
                MemorySize.ofMB(100), Duration.ofMillis(100), 10, RateLimiter.Mode.READS_ONLY, false);
             var opts = Options.newOptions().setCreateIfMissing(true).setRateLimiter(sut);
             var db = RocksDB.openReadWrite(dir, opts)) {

            // When / Then
            assertThat(db).isNotNull();
        }
    }

    @Test
    void createWithMode_allIoAutoTuned(@TempDir Path dir) {
        // Given
        try (var sut = RateLimiter.createWithMode(
                MemorySize.ofMB(100), Duration.ofMillis(100), 10, RateLimiter.Mode.ALL_IO, true);
             var opts = Options.newOptions().setCreateIfMissing(true).setRateLimiter(sut);
             var db = RocksDB.openReadWrite(dir, opts)) {

            // When / Then
            assertThat(db).isNotNull();
        }
    }

    @Test
    void mode_valuesMatchExpectedOrdinals() {
        // Given / When / Then
        assertThat(RateLimiter.Mode.READS_ONLY.value).isZero();
        assertThat(RateLimiter.Mode.WRITES_ONLY.value).isEqualTo(1);
        assertThat(RateLimiter.Mode.ALL_IO.value).isEqualTo(2);
    }

    @Test
    void sharedOwnership_survivesIndependentClose() {
        // Given — RateLimiter is not owned by Options; both may be closed independently
        var sut = RateLimiter.create(MemorySize.ofMB(10));
        var opts = Options.newOptions().setCreateIfMissing(true).setRateLimiter(sut);
        opts.close();

        // When
        ThrowingCallable action = sut::close;

        // Then — the limiter itself is still usable/closable after Options is gone
        assertThatCode(action).doesNotThrowAnyException();
    }

    @Test
    void close_isIdempotent() {
        // Given — an already-closed instance
        var sut = RateLimiter.create(MemorySize.ofMB(10));
        sut.close();

        // When
        ThrowingCallable secondClose = sut::close;

        // Then — closing twice must not crash the JVM
        assertThatCode(secondClose).doesNotThrowAnyException();
    }

    @Test
    void create_rejectsZeroRefillPeriod() {
        // Given

        // When
        ThrowingCallable action = () -> RateLimiter.create(MemorySize.ofMB(1), Duration.ZERO, 10);

        // Then
        assertThatThrownBy(action).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void createAutoTuned_rejectsSubMicrosecondRefillPeriod() {
        // Given -- RocksDB takes whole microseconds, so 999 ns truncates to zero

        // When
        ThrowingCallable action = () -> RateLimiter.createAutoTuned(MemorySize.ofMB(1), Duration.ofNanos(999), 10);

        // Then
        assertThatThrownBy(action).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void createWithMode_rejectsZeroFairness() {
        // Given

        // When
        ThrowingCallable action = () -> RateLimiter.createWithMode(
                MemorySize.ofMB(1), Duration.ofMillis(100), 0, RateLimiter.Mode.ALL_IO, false);

        // Then
        assertThatThrownBy(action).isInstanceOf(IllegalArgumentException.class);
    }
}
