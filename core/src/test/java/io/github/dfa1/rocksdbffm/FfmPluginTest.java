package io.github.dfa1.rocksdbffm;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class FfmPluginTest {

    @Test
    void versionString_isTheBundledRocksDbVersion() {
        // Given — the bundled librocksdb, built with the native/ffm plugin

        // When
        var version = FfmPlugin.versionString();

        // Then — the version AGENTS.md pins; update it when bumping the submodule
        assertThat(version).contains("11.14.0");
    }

    @Test
    void exports_isFalseForAnUnknownSymbol() {
        // Given
        var unknown = "rocksdb_ffm_no_such_function";

        // When
        var exported = NativeLibrary.exports(unknown);

        // Then
        assertThat(exported).isFalse();
    }
}
