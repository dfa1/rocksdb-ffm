package io.github.dfa1.rocksdbffm.sstdump;

import io.github.dfa1.rocksdbffm.NativeTool;
import io.github.dfa1.rocksdbffm.Options;
import io.github.dfa1.rocksdbffm.SstFileWriter;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SstDumpToolTest {

    @Test
    void identify_validSstFile_isSuccessful(@TempDir Path dir) {
        // Given
        Path sstPath = writeSstFile(dir);

        // When
        NativeTool.Result result = SstDumpTool.identify(sstPath);

        // Then
        assertThat(result.isSuccess())
                .as("exitCode=%d stdout=%s stderr=%s", result.exitCode(), result.stdout(), result.stderr())
                .isTrue();
    }

    @Test
    void identify_notAnSstFile_fails(@TempDir Path dir) throws Exception {
        // Given
        Path notSst = dir.resolve("not-an-sst.txt");
        Files.writeString(notSst, "not an sst file");

        // When
        NativeTool.Result result = SstDumpTool.identify(notSst);

        // Then
        assertThat(result.isSuccess()).isFalse();
    }

    @Test
    void request_noCommand_throwsIllegalStateException(@TempDir Path dir) {
        // Given
        var request = SstDumpTool.request(writeSstFile(dir));

        // When / Then
        assertThatThrownBy(request::run).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void request_scanCommand_printsKeys(@TempDir Path dir) {
        // Given
        Path sstPath = writeSstFile(dir);

        // When
        NativeTool.Result result = SstDumpTool.request(sstPath).command(SstDumpCommand.SCAN).run();

        // Then
        assertThat(result.isSuccess())
                .as("exitCode=%d stdout=%s stderr=%s", result.exitCode(), result.stdout(), result.stderr())
                .isTrue();
        assertThat(result.stdout()).contains("aaa").contains("bbb");
    }

    @Test
    void request_withPrefix_restrictsScanToMatchingKeys(@TempDir Path dir) {
        // Given
        Path sstPath = writeSstFile(dir);

        // When
        NativeTool.Result result = SstDumpTool.request(sstPath)
                .command(SstDumpCommand.SCAN)
                .prefix("aa")
                .run();

        // Then
        assertThat(result.isSuccess())
                .as("exitCode=%d stdout=%s stderr=%s", result.exitCode(), result.stdout(), result.stderr())
                .isTrue();
        assertThat(result.stdout()).contains("aaa").doesNotContain("bbb");
    }

    @Test
    @DisabledOnOs(value = OS.WINDOWS, disabledReason = "upstream sst_dump parses --read_num with sscanf(\"%lu\") into a "
            + "64-bit variable it never initializes, so the cap is random on Windows; "
            + "re-enable once https://github.com/meta/rocksdb/issues/15574 is fixed and the submodule has it")
    void request_withReadNum_capsTheNumberOfEntriesScanned(@TempDir Path dir) {
        // Given
        Path sstPath = writeSstFile(dir);

        // When
        NativeTool.Result result = SstDumpTool.request(sstPath)
                .command(SstDumpCommand.SCAN)
                .readNum(1)
                .run();

        // Then
        assertThat(result.isSuccess())
                .as("exitCode=%d stdout=%s stderr=%s", result.exitCode(), result.stdout(), result.stderr())
                .isTrue();
        assertThat(result.stdout()).contains("aaa").doesNotContain("bbb");
    }

    @Test
    void request_withShowProperties_printsTablePropertiesSection(@TempDir Path dir) {
        // Given
        Path sstPath = writeSstFile(dir);

        // When
        NativeTool.Result result = SstDumpTool.request(sstPath)
                .command(SstDumpCommand.SCAN)
                .showProperties()
                .run();

        // Then
        assertThat(result.isSuccess())
                .as("exitCode=%d stdout=%s stderr=%s", result.exitCode(), result.stdout(), result.stderr())
                .isTrue();
        assertThat(result.stdout()).contains("Table Properties");
    }

    @Test
    void request_withOutputHex_printsHexEncodedKeysAndValues(@TempDir Path dir) {
        // Given
        Path sstPath = writeSstFile(dir);

        // When
        NativeTool.Result result = SstDumpTool.request(sstPath)
                .command(SstDumpCommand.SCAN)
                .outputHex()
                .run();

        // Then
        assertThat(result.isSuccess())
                .as("exitCode=%d stdout=%s stderr=%s", result.exitCode(), result.stdout(), result.stderr())
                .isTrue();
        // quoted forms only: the "options.env is <address>" header line can contain "aaa" by chance
        assertThat(result.stdout()).contains("'616161'").doesNotContain("'aaa'");
    }

    @Test
    void request_withFromToVerifyChecksumAndExtraArgs_isSuccessful(@TempDir Path dir) {
        // Given
        Path sstPath = writeSstFile(dir);

        // When
        NativeTool.Result result = SstDumpTool.request(sstPath)
                .command(SstDumpCommand.SCAN)
                .from("aaa")
                .to("ccc")
                .verifyChecksum()
                .extraArgs("--output_hex")
                .run();

        // Then
        assertThat(result.isSuccess())
                .as("exitCode=%d stdout=%s stderr=%s", result.exitCode(), result.stdout(), result.stderr())
                .isTrue();
    }

    private static Path writeSstFile(Path dir) {
        Path sstPath = dir.resolve("data.sst");
        try (var opts = Options.newOptions().setCreateIfMissing(true);
             var writer = SstFileWriter.newSstFileWriter(opts)) {
            writer.open(sstPath);
            writer.put("aaa".getBytes(), "val1".getBytes());
            writer.put("bbb".getBytes(), "val2".getBytes());
            writer.finish();
        }
        return sstPath;
    }
}
