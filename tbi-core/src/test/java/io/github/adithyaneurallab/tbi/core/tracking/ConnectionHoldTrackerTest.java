package io.github.adithyaneurallab.tbi.core.tracking;

import org.junit.jupiter.api.Test;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

class ConnectionHoldTrackerTest {

    @Test
    void tracksFinalHoldAndOverlapAfterClose() throws InterruptedException {
        ConnectionHoldTracker tracker = new ConnectionHoldTracker();
        var lease = tracker.onCheckout("primary", "tx-1", Thread.currentThread().getId());
        Thread.sleep(5);
        long dispatch = tracker.nowNanos();
        Thread.sleep(10);
        lease.close();
        long completion = tracker.nowNanos();

        var snap = tracker.snapshotAtCompletion(lease, dispatch, completion);
        assertThat(snap.stillHeldAtCompletion()).isFalse();
        assertThat(snap.finalHoldNanosAfterRelease()).isGreaterThanOrEqualTo(snap.elapsedHoldNanosAtDispatch());
        assertThat(snap.overlapNanos()).isPositive();
        assertThat(tracker.activeLeases()).isEmpty();
    }

    @Test
    void isolatesConcurrentTransactions() throws InterruptedException {
        ConnectionHoldTracker tracker = new ConnectionHoldTracker();
        ExecutorService pool = Executors.newFixedThreadPool(4);
        CountDownLatch latch = new CountDownLatch(8);

        for (int i = 0; i < 8; i++) {
            int idx = i;
            pool.submit(() -> {
                try (var lease = tracker.onCheckout("ds-" + (idx % 2), "tx-" + idx, Thread.currentThread().getId())) {
                    assertThat(tracker.findActiveLease("tx-" + idx, Thread.currentThread().getId()))
                            .isPresent()
                            .get()
                            .extracting(ConnectionHoldTracker.ConnectionLease::connectionId)
                            .isEqualTo(lease.connectionId());
                } finally {
                    latch.countDown();
                }
            });
        }

        assertThat(latch.await(5, TimeUnit.SECONDS)).isTrue();
        pool.shutdownNow();
        assertThat(tracker.activeLeases()).isEmpty();
    }
}
