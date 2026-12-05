package io.github.dfa1.rocksdbffm;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ImportColumnFamilyOptionsTest {

    @Test
    void rejectTooOldFile_defaultsToFalse() {
        // Given
        try (var opts = ImportColumnFamilyOptions.newImportColumnFamilyOptions()) {
            // When
            boolean rejectTooOldFile = opts.isRejectTooOldFile();

            // Then
            assertThat(rejectTooOldFile).isFalse();
        }
    }

    @Test
    void rejectTooOldFile_roundTrips() {
        // Given
        try (var opts = ImportColumnFamilyOptions.newImportColumnFamilyOptions()) {
            // When
            opts.setRejectTooOldFile(true);
            boolean enabled = opts.isRejectTooOldFile();
            opts.setRejectTooOldFile(false);
            boolean disabled = opts.isRejectTooOldFile();

            // Then
            assertThat(enabled).isTrue();
            assertThat(disabled).isFalse();
        }
    }

    @Test
    void moveFiles_roundTrips() {
        // Given
        try (var opts = ImportColumnFamilyOptions.newImportColumnFamilyOptions()) {
            // When
            boolean defaultValue = opts.isMoveFiles();
            opts.setMoveFiles(true);
            boolean enabled = opts.isMoveFiles();

            // Then
            assertThat(defaultValue).isFalse();
            assertThat(enabled).isTrue();
        }
    }

    @Test
    void setters_supportChaining() {
        // Given
        // no prior setup required

        // When
        try (var opts = ImportColumnFamilyOptions.newImportColumnFamilyOptions()
                .setMoveFiles(true)
                .setRejectTooOldFile(true)) {
            boolean moveFiles = opts.isMoveFiles();
            boolean rejectTooOldFile = opts.isRejectTooOldFile();

            // Then
            assertThat(moveFiles).isTrue();
            assertThat(rejectTooOldFile).isTrue();
        }
    }
}
