package io.github.dfa1.rocksdbffm;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class LoggerTest {

    @Test
    void stderrLogger_canBeCreatedAndClosed() {
        // Given / When / Then — no exception
        try (var logger = Logger.newStderrLogger(LogLevel.WARN, "test")) {
            assertThat(logger).isNotNull();
        }
    }

    @Test
    void stderrLogger_withNullPrefix() {
        try (var logger = Logger.newStderrLogger(LogLevel.ERROR, null)) {
            assertThat(logger).isNotNull();
        }
    }

    @Test
    void callbackLogger_receivesMessages(@TempDir Path dir) {
        // Given
        List<String> messages = new ArrayList<>();
        List<LogLevel> levels = new ArrayList<>();

        try (var logger = Logger.newCallbackLogger(LogLevel.INFO, (level, msg) -> {
            levels.add(level);
            messages.add(msg);
            System.out.println(level + ": " + msg);
        });
             var opts = Options.newOptions().setCreateIfMissing(true).setInfoLog(logger);
             var db = RocksDB.openReadWrite(dir, opts)) {

            // When — trigger at least one internal log message via a flush
            db.put("k".getBytes(), "v".getBytes());
        }

        // Then — at least one message should have been delivered
        assertThat(messages).isNotEmpty();
        assertThat(levels).isNotEmpty().allSatisfy(l -> assertThat(l).isNotNull());
    }

    @Test
    void callbackLogger_throwingCallback_doesNotCrashJvm(@TempDir Path dir) {
        // Given — a callback that violates its "must not throw" contract. At LogLevel.INFO,
        // RocksDB's own startup logging (options dump, manifest, ...) re-triggers it dozens of
        // times per run, each dispatch dutifully logging the exception it caught — genuinely
        // useful in production, just not something this test's own output needs repeated at
        // full stack-trace length, so Logger's own diagnostic logging is muted for the duration.
        java.util.logging.Logger julLogger = java.util.logging.Logger.getLogger(Logger.class.getName());
        java.util.logging.Level originalLevel = julLogger.getLevel();
        julLogger.setLevel(java.util.logging.Level.OFF);
        try (var logger = Logger.newCallbackLogger(LogLevel.INFO, (level, msg) -> {
            throw new RuntimeException("boom from user callback");
        });
             var opts = Options.newOptions().setCreateIfMissing(true).setInfoLog(logger);
             var db = RocksDB.openReadWrite(dir, opts)) {

            // When — opening the DB and writing triggers internal log events, which
            // invoke the throwing callback from the native upcall dispatch
            db.put("k".getBytes(), "v".getBytes());

            // Then — reaching this line means the exception was swallowed inside the
            // upcall dispatch rather than escaping into native code and aborting the JVM
            assertThat(db.get("k".getBytes())).isEqualTo("v".getBytes());
        } finally {
            julLogger.setLevel(originalLevel);
        }
    }

    @Test
    void setInfoLogLevel_roundTrips() {
        // Given / When / Then
        try (var opts = Options.newOptions()) {
            opts.setInfoLogLevel(LogLevel.WARN);
            assertThat(opts.getInfoLogLevel()).isEqualTo(LogLevel.WARN);

            opts.setInfoLogLevel(LogLevel.ERROR);
            assertThat(opts.getInfoLogLevel()).isEqualTo(LogLevel.ERROR);
        }
    }

    @Test
    void callbackLogger_canBeClosedAfterPassedToOptions(@TempDir Path dir) {
        // Given — close the logger before the DB, to verify RocksDB holds its own reference
        List<String> messages = new ArrayList<>();
        Logger logger = Logger.newCallbackLogger(LogLevel.DEBUG, (level, msg) -> messages.add(msg));

        try (var opts = Options.newOptions().setCreateIfMissing(true).setInfoLog(logger)) {
            logger.close(); // safe: RocksDB still holds a shared_ptr reference

            // When
            try (var db = RocksDB.openReadWrite(dir, opts)) {
                db.put("k".getBytes(), "v".getBytes());
            }
        }

        // Then — no crash; messages may or may not arrive after the upcall arena is closed
        assertThat(messages).isEmpty();
    }
}
