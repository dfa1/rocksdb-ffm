package io.github.dfa1.rocksdbffm.workload;

import io.github.dfa1.rocksdbffm.Options;
import io.github.dfa1.rocksdbffm.ReadWriteDB;
import io.github.dfa1.rocksdbffm.RocksDB;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.io.ByteArrayOutputStream;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.zip.Deflater;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DatasetIntegrationTest {

    private static List<byte[]> scan(ReadWriteDB db) {
        List<byte[]> keys = new ArrayList<>();
        try (var it = db.newIterator()) {
            for (it.seekToFirst(); it.isValid(); it.next()) {
                keys.add(it.key());
            }
        }
        return keys;
    }

    private static double deflateRatio(byte[] data) {
        var deflater = new Deflater();
        deflater.setInput(data);
        deflater.finish();
        var out = new ByteArrayOutputStream();
        byte[] buffer = new byte[4096];
        while (!deflater.finished()) {
            out.write(buffer, 0, deflater.deflate(buffer));
        }
        deflater.end();
        return (double) out.size() / data.length;
    }

    @ParameterizedTest
    @EnumSource(Dataset.LoadMode.class)
    void loadWritesEveryKeyOnceInKeyOrder(Dataset.LoadMode mode, @TempDir Path dir) {
        // Given — a key count that is not a power of two, so the random permutation has to cycle-walk
        var dataset = Dataset.builder().numKeys(5_003).order(Dataset.Order.RANDOM).loadMode(mode).build();
        try (var options = Options.newOptions().setCreateIfMissing(true);
             ReadWriteDB db = RocksDB.openReadWrite(dir, options)) {

            // When
            dataset.load(db);
            List<byte[]> keys = scan(db);

            // Then
            assertThat(keys).hasSize(5_003);
            for (int i = 0; i < keys.size(); i++) {
                assertThat(keys.get(i)).as("key %d", i).isEqualTo(dataset.key(i));
            }
        }
    }

    @Test
    void missingKeysAreAbsentAndSortBetweenNeighbors(@TempDir Path dir) {
        // Given
        var dataset = Dataset.builder().numKeys(1_000).build();
        try (var options = Options.newOptions().setCreateIfMissing(true);
             ReadWriteDB db = RocksDB.openReadWrite(dir, options)) {
            dataset.load(db);

            // When
            byte[] found = db.get(dataset.missingKey(500));
            int belowNext = Arrays.compareUnsigned(dataset.missingKey(500), dataset.key(501));
            int aboveOwn = Arrays.compareUnsigned(dataset.missingKey(500), dataset.key(500));

            // Then
            assertThat(found).isNull();
            assertThat(belowNext).isNegative();
            assertThat(aboveOwn).isPositive();
        }
    }

    @Test
    void valuesRoundTripAndHaveTheRequestedSize(@TempDir Path dir) {
        // Given
        var dataset = Dataset.builder().numKeys(1_000).valueSize(333).order(Dataset.Order.RANDOM).build();
        try (var options = Options.newOptions().setCreateIfMissing(true);
             ReadWriteDB db = RocksDB.openReadWrite(dir, options)) {
            dataset.load(db);

            // When
            byte[] stored = db.get(dataset.key(777));

            // Then
            assertThat(stored).hasSize(333).isEqualTo(dataset.value(777));
        }
    }

    @Test
    void compressionRatioControlsHowMuchValuesShrink() {
        // Given — 50 consecutive values concatenated, as they would sit in one data block
        var random = Dataset.builder().valueSize(200).compressionRatio(1.0).build();
        var half = Dataset.builder().valueSize(200).compressionRatio(0.5).build();
        var randomBlock = new ByteArrayOutputStream();
        var halfBlock = new ByteArrayOutputStream();
        for (int i = 0; i < 50; i++) {
            randomBlock.writeBytes(random.value(i));
            halfBlock.writeBytes(half.value(i));
        }

        // When
        double randomRatio = deflateRatio(randomBlock.toByteArray());
        double halfRatio = deflateRatio(halfBlock.toByteArray());

        // Then — neighboring values must not share bytes (a seeding bug once made value i+1 value i shifted by one)
        assertThat(randomRatio).isGreaterThan(0.95);
        assertThat(halfRatio).isBetween(0.45, 0.65);
    }

    @Test
    void prefixesGroupConsecutiveKeys() {
        // Given
        var dataset = Dataset.builder().numKeys(1_000).keySize(24).keysPerPrefix(10).build();

        // When
        byte[] firstOfGroup = Arrays.copyOf(dataset.key(30), Dataset.PREFIX_LENGTH);
        byte[] lastOfGroup = Arrays.copyOf(dataset.key(39), Dataset.PREFIX_LENGTH);
        byte[] nextGroup = Arrays.copyOf(dataset.key(40), Dataset.PREFIX_LENGTH);

        // Then
        assertThat(firstOfGroup).isEqualTo(dataset.prefix(3)).isEqualTo(lastOfGroup);
        assertThat(nextGroup).isEqualTo(dataset.prefix(4));
    }

    @Test
    void rejectsAKeySizeTooSmallForTheLayout() {
        // Given
        var builder = Dataset.builder().keySize(8).keysPerPrefix(10);

        // When
        var thrown = assertThatThrownBy(builder::build);

        // Then
        thrown.isInstanceOf(IllegalArgumentException.class);
    }
}
