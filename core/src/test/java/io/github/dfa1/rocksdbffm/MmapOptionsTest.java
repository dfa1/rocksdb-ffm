package io.github.dfa1.rocksdbffm;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

class MmapOptionsTest {

    @Test
    void allowMmapOptions_roundTrip() {
        // Given
        try (Options options = Options.newOptions()) {
            // When
            options.setAllowMmapReads(true);
            options.setAllowMmapWrites(true);

            boolean mmapReadsEnabled = options.getAllowMmapReads();
            boolean mmapWritesEnabled = options.getAllowMmapWrites();

            // Then
            assertThat(mmapReadsEnabled).isTrue();
            assertThat(mmapWritesEnabled).isTrue();

            // When
            options.setAllowMmapReads(false);
            options.setAllowMmapWrites(false);

            boolean mmapReadsDisabled = options.getAllowMmapReads();
            boolean mmapWritesDisabled = options.getAllowMmapWrites();

            // Then
            assertThat(mmapReadsDisabled).isFalse();
            assertThat(mmapWritesDisabled).isFalse();
        }
    }

    @Test
    void cuckooTable_withMmapReads_writesAndReadsBack(@TempDir Path dir) {
        // Given
        byte[] key = "key00001".getBytes(StandardCharsets.UTF_8);
        byte[] value = "cuckoo-value".getBytes(StandardCharsets.UTF_8);

        // When
        try (var cuckoo = CuckooTableOptions.newCuckooTableOptions();
             var options = Options.newOptions()
                 .setCreateIfMissing(true)
                 .setAllowMmapReads(true)
                 .setAllowMmapWrites(true)
                 .setTableFormatConfig(cuckoo);
             var db = RocksDB.openReadWrite(dir, options);
             var flush = FlushOptions.newFlushOptions().setWait(true)) {

            db.put(key, value);
            db.flush(flush);
        }

        // Then: reopen the database and read the flushed Cuckoo SST.
        try (var cuckoo = CuckooTableOptions.newCuckooTableOptions();
             var options = Options.newOptions()
                 .setAllowMmapReads(true)
                 .setAllowMmapWrites(true)
                 .setTableFormatConfig(cuckoo);
             var db = RocksDB.openReadOnly(dir, options)) {

            byte[] actualValue = db.get(key);

            assertThat(actualValue).containsExactly(value);
        }
    }
}
