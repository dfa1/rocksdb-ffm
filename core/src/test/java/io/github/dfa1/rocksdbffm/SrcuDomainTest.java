package io.github.dfa1.rocksdbffm;

import org.junit.jupiter.api.Test;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

class SrcuDomainTest {

    @Test
    void synchronize_withNoReaders_returnsAtOnce() {
        // Given
        var domain = new SrcuDomain();

        // When
        var thrown = catchThrowable(domain::synchronize);

        // Then
        assertThat(thrown).isNull();
        assertThat(domain.openSections()).isZero();
    }

    @Test
    void synchronize_waitsForAReaderInsideASection() throws Exception {
        // Given -- a reader parked inside a section on another thread
        var domain = new SrcuDomain();
        var inside = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        var reader = CompletableFuture.runAsync(() -> {
            int token = domain.enter();
            try {
                inside.countDown();
                await(release);
            } finally {
                domain.exit(token);
            }
        });
        inside.await();

        // When
        var grace = CompletableFuture.runAsync(domain::synchronize);
        var finishedEarly = isDoneWithin(grace, 300);
        release.countDown();
        reader.get(10, TimeUnit.SECONDS);
        grace.get(10, TimeUnit.SECONDS);

        // Then
        assertThat(finishedEarly).isFalse();
        assertThat(domain.openSections()).isZero();
    }

    @Test
    void enter_duringAGracePeriod_isNotBlockedAndDoesNotDelayIt() throws Exception {
        // Given -- a grace period waiting for a reader that is still inside
        var domain = new SrcuDomain();
        var inside = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        var reader = CompletableFuture.runAsync(() -> {
            int token = domain.enter();
            try {
                inside.countDown();
                await(release);
            } finally {
                domain.exit(token);
            }
        });
        inside.await();
        var grace = CompletableFuture.runAsync(domain::synchronize);
        isDoneWithin(grace, 300);

        // When -- a new reader comes and goes while the grace period is waiting
        var lateReader = CompletableFuture.supplyAsync(() -> {
            int token = domain.enter();
            domain.exit(token);
            return token;
        });
        var lateBank = lateReader.get(10, TimeUnit.SECONDS);
        var graceStillWaiting = !grace.isDone();
        release.countDown();
        reader.get(10, TimeUnit.SECONDS);
        grace.get(10, TimeUnit.SECONDS);

        // Then -- the late reader counted in the other bank, so it was never waited for
        assertThat(lateBank).isEqualTo(1);
        assertThat(graceStillWaiting).isTrue();
        assertThat(domain.openSections()).isZero();
    }

    @Test
    void synchronize_waitsOnlyForReadersThatBeganBeforeIt() throws Exception {
        // Given -- a reader that enters after a first grace period and never leaves until released
        var domain = new SrcuDomain();
        domain.synchronize();
        int token = domain.enter();

        // When
        var grace = CompletableFuture.runAsync(domain::synchronize);
        var finishedEarly = isDoneWithin(grace, 300);
        domain.exit(token);
        grace.get(10, TimeUnit.SECONDS);

        // Then
        assertThat(finishedEarly).isFalse();
        assertThat(domain.openSections()).isZero();
    }

    @Test
    void banksBalance_afterASectionThatThrows() {
        // Given
        var domain = new SrcuDomain();

        // When
        var thrown = catchThrowable(() -> {
            int token = domain.enter();
            try {
                throw new IllegalStateException("boom");
            } finally {
                domain.exit(token);
            }
        });
        domain.synchronize();
        var thrownAfterFlip = catchThrowable(() -> {
            int token = domain.enter();
            try {
                throw new IllegalStateException("boom");
            } finally {
                domain.exit(token);
            }
        });

        // Then
        assertThat(thrown).isInstanceOf(IllegalStateException.class);
        assertThat(thrownAfterFlip).isInstanceOf(IllegalStateException.class);
        assertThat(domain.openSections()).isZero();
    }

    @Test
    void synchronize_underConcurrentReadersAndGracePeriods_neverHangsAndBalances() throws Exception {
        // Given
        var domain = new SrcuDomain();
        var stop = new java.util.concurrent.atomic.AtomicBoolean();
        var readers = java.util.stream.IntStream.range(0, 4).mapToObj(_ -> CompletableFuture.runAsync(() -> {
            while (!stop.get()) {
                int token = domain.enter();
                domain.exit(token);
            }
        })).toList();

        // When
        var graces = java.util.stream.IntStream.range(0, 2).mapToObj(_ -> CompletableFuture.runAsync(() -> {
            for (int i = 0; i < 200; i++) {
                domain.synchronize();
            }
        })).toList();
        for (var grace : graces) {
            grace.get(30, TimeUnit.SECONDS);
        }
        stop.set(true);
        for (var reader : readers) {
            reader.get(10, TimeUnit.SECONDS);
        }

        // Then -- steady load never starved a grace period, and nothing leaked
        assertThat(domain.openSections()).isZero();
    }

    private static boolean isDoneWithin(CompletableFuture<?> future, long millis) {
        try {
            future.get(millis, TimeUnit.MILLISECONDS);
            return true;
        } catch (Exception _) {
            return false;
        }
    }

    private static void await(CountDownLatch latch) {
        try {
            latch.await();
        } catch (InterruptedException _) {
            Thread.currentThread().interrupt();
        }
    }
}
