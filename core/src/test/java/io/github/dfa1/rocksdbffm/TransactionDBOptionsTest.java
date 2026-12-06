package io.github.dfa1.rocksdbffm;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TransactionDBOptionsTest {

    @Test
    void setMaxNumLocks_roundTrips() {
        // Given
        try (var sut = TransactionDBOptions.newTransactionDBOptions()) {

            // When
            sut.setMaxNumLocks(42);

            // Then
            assertThat(sut.getMaxNumLocks()).isEqualTo(42);
        }
    }

    @Test
    void setMaxNumDeadlocks_roundTrips() {
        // Given
        try (var sut = TransactionDBOptions.newTransactionDBOptions()) {

            // When
            sut.setMaxNumDeadlocks(10);

            // Then
            assertThat(sut.getMaxNumDeadlocks()).isEqualTo(10);
        }
    }

    @Test
    void setNumStripes_rejectsNegative() {
        // Given
        try (var sut = TransactionDBOptions.newTransactionDBOptions()) {

            // When
            ThrowingCallable action = () -> sut.setNumStripes(-1);

            // Then
            assertThatThrownBy(action).isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Test
    void setNumStripes_roundTrips() {
        // Given
        try (var sut = TransactionDBOptions.newTransactionDBOptions()) {

            // When
            sut.setNumStripes(32);

            // Then
            assertThat(sut.getNumStripes()).isEqualTo(32);
        }
    }

    @Test
    void setTransactionLockTimeout_roundTrips() {
        // Given
        try (var sut = TransactionDBOptions.newTransactionDBOptions()) {

            // When
            sut.setTransactionLockTimeout(Duration.ofSeconds(5));

            // Then
            assertThat(sut.getTransactionLockTimeout()).isEqualTo(Duration.ofSeconds(5));
        }
    }

    @Test
    void setTransactionLockTimeout_null_meansWaitForever() {
        // Given
        try (var sut = TransactionDBOptions.newTransactionDBOptions()) {

            // When
            sut.setTransactionLockTimeout(null);

            // Then
            assertThat(sut.getTransactionLockTimeout()).isNull();
        }
    }

    @Test
    void setDefaultLockTimeout_roundTrips() {
        // Given
        try (var sut = TransactionDBOptions.newTransactionDBOptions()) {

            // When
            sut.setDefaultLockTimeout(Duration.ofSeconds(2));

            // Then
            assertThat(sut.getDefaultLockTimeout()).isEqualTo(Duration.ofSeconds(2));
        }
    }

    @Test
    void setDefaultLockTimeout_null_meansWaitForever() {
        // Given
        try (var sut = TransactionDBOptions.newTransactionDBOptions()) {

            // When
            sut.setDefaultLockTimeout(null);

            // Then
            assertThat(sut.getDefaultLockTimeout()).isNull();
        }
    }

    @Test
    void setWritePolicy_roundTrips() {
        // Given
        try (var sut = TransactionDBOptions.newTransactionDBOptions()) {

            // When
            sut.setWritePolicy(WritePolicy.WRITE_PREPARED);

            // Then
            assertThat(sut.getWritePolicy()).isEqualTo(WritePolicy.WRITE_PREPARED);
        }
    }

    @Test
    void setRollbackMergeOperands_roundTrips() {
        // Given
        try (var sut = TransactionDBOptions.newTransactionDBOptions()) {

            // When
            sut.setRollbackMergeOperands(true);

            // Then
            assertThat(sut.getRollbackMergeOperands()).isTrue();
        }
    }

    @Test
    void setUsePerKeyPointLockMgr_roundTrips() {
        // Given
        try (var sut = TransactionDBOptions.newTransactionDBOptions()) {

            // When
            sut.setUsePerKeyPointLockMgr(true);

            // Then
            assertThat(sut.getUsePerKeyPointLockMgr()).isTrue();
        }
    }

    @Test
    void setSkipConcurrencyControl_roundTrips() {
        // Given
        try (var sut = TransactionDBOptions.newTransactionDBOptions()) {

            // When
            sut.setSkipConcurrencyControl(true);

            // Then
            assertThat(sut.getSkipConcurrencyControl()).isTrue();
        }
    }

    @Test
    void setDefaultWriteBatchFlushThreshold_roundTrips() {
        // Given
        try (var sut = TransactionDBOptions.newTransactionDBOptions()) {

            // When
            sut.setDefaultWriteBatchFlushThreshold(MemorySize.ofBytes(1024));

            // Then
            assertThat(sut.getDefaultWriteBatchFlushThreshold()).isEqualTo(MemorySize.ofBytes(1024));
        }
    }

    @Test
    void setEnableUdtValidation_roundTrips() {
        // Given
        try (var sut = TransactionDBOptions.newTransactionDBOptions()) {

            // When
            sut.setEnableUdtValidation(true);

            // Then
            assertThat(sut.getEnableUdtValidation()).isTrue();
        }
    }

    @Test
    void setTxnCommitBypassMemtableThreshold_roundTrips() {
        // Given
        try (var sut = TransactionDBOptions.newTransactionDBOptions()) {

            // When
            sut.setTxnCommitBypassMemtableThreshold(100);

            // Then
            assertThat(sut.getTxnCommitBypassMemtableThreshold()).isEqualTo(100);
        }
    }
}
