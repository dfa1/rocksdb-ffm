package io.github.dfa1.rocksdbffm;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PerfLevelTest {

    @ParameterizedTest
    @EnumSource(PerfLevel.class)
    void fromValue_roundTrips(PerfLevel level) {
        // Given / When
        var result = PerfLevel.fromValue(level.value);

        // Then
        assertThat(result).isEqualTo(level);
    }

    @Test
    void fromValue_rejectsUnknownValue() {
        // Given / When / Then
        assertThatThrownBy(() -> PerfLevel.fromValue(-1)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void values_matchExpectedOrdinals() {
        // Given / When / Then
        assertThat(PerfLevel.UNINITIALIZED.value).isZero();
        assertThat(PerfLevel.DISABLE.value).isEqualTo(1);
        assertThat(PerfLevel.ENABLE_COUNT.value).isEqualTo(2);
        assertThat(PerfLevel.ENABLE_WAIT.value).isEqualTo(3);
        assertThat(PerfLevel.ENABLE_TIME_EXCEPT_FOR_MUTEX.value).isEqualTo(4);
        assertThat(PerfLevel.ENABLE_TIME_AND_CPU_TIME_EXCEPT_FOR_MUTEX.value).isEqualTo(5);
        assertThat(PerfLevel.ENABLE_TIME.value).isEqualTo(6);
    }
}
