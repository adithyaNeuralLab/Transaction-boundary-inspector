package io.github.adithyaneurallab.tbi.core.tracking;

import io.github.adithyaneurallab.tbi.core.model.ConnectionHoldSnapshot;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Tracks JDBC connection checkout and logical close timestamps using a monotonic clock
 * ({@link System#nanoTime()}) without ever acquiring connections for inspection.
 *
 * <p>Handles:
 * <ul>
 *     <li>Lazy connection acquisition (no record exists until checkout actually succeeds)</li>
 *     <li>Multiple DataSources (tracked by {@code dataSourceAlias})</li>
 *     <li>Transaction suspension and {@code REQUIRES_NEW} (correlated by transaction correlation ID)</li>
 *     <li>Connection reuse (each logical checkout creates a fresh {@link ConnectionLease})</li>
 * </ul>
 */
public final class ConnectionHoldTracker {

    private final AtomicLong idGenerator = new AtomicLong(1);
    private final Map<String, ConnectionLease> activeById = new ConcurrentHashMap<>();
    private final Map<String, ConnectionLease> recentlyClosedById = new ConcurrentHashMap<>();
    private final AtomicLong monotonicClockOffset = new AtomicLong(0);

    /**
     * Records a successful logical connection checkout.
     *
     * @param dataSourceAlias     logical alias of the DataSource
     * @param transactionCorrId   inspector correlation ID of the active transaction (nullable)
     * @param ownerThreadId       thread ID that checked out the connection
     * @return lease handle whose {@link ConnectionLease#close()} must be called on logical close
     */
    public ConnectionLease onCheckout(String dataSourceAlias, String transactionCorrId, long ownerThreadId) {
        String alias = (dataSourceAlias == null || dataSourceAlias.isBlank()) ? "default" : dataSourceAlias;
        String leaseId = alias + "#conn-" + idGenerator.getAndIncrement();
        long checkoutNanos = nowNanos();
        ConnectionLease lease = new ConnectionLease(leaseId, alias, transactionCorrId, ownerThreadId, checkoutNanos, this);
        activeById.put(leaseId, lease);
        return lease;
    }

    /**
     * Looks up a currently active connection lease correlated with the given transaction
     * correlation ID (preferred). If none matches by correlation ID, falls back to the most recent
     * uncorrelated lease owned by {@code threadId} (covers frameworks such as Spring's
     * {@code DataSourceTransactionManager} that acquire the JDBC connection inside
     * {@code doBegin()} before {@code isActualTransactionActive()} becomes {@code true}).
     */
    public Optional<ConnectionLease> findActiveLease(String transactionCorrId, long threadId) {
        if (transactionCorrId != null && !transactionCorrId.isBlank()) {
            Optional<ConnectionLease> exact = activeById.values().stream()
                    .filter(lease -> transactionCorrId.equals(lease.transactionCorrId()))
                    .min(Comparator.comparingLong(ConnectionLease::checkoutNanos));
            if (exact.isPresent()) {
                return exact;
            }
        }
        return activeById.values().stream()
                .filter(lease -> lease.ownerThreadId() == threadId && lease.transactionCorrId() == null)
                .max(Comparator.comparingLong(ConnectionLease::checkoutNanos));
    }

    /**
     * Returns all currently active leases for diagnostics and tests.
     */
    public List<ConnectionLease> activeLeases() {
        return new ArrayList<>(activeById.values());
    }

    /**
     * Builds a dispatch-time snapshot from an active lease.
     */
    public ConnectionHoldSnapshot snapshotAtDispatch(ConnectionLease lease, long dispatchNanos) {
        long elapsedAtDispatch = Math.max(0L, dispatchNanos - lease.checkoutNanos());
        return new ConnectionHoldSnapshot(
                lease.dataSourceAlias(),
                lease.connectionId(),
                elapsedAtDispatch,
                null,
                null,
                true
        );
    }

    /**
     * Builds a completion-time snapshot computing final hold time (only if logically closed)
     * and observed overlap between the connection hold window and the HTTP call window.
     */
    public ConnectionHoldSnapshot snapshotAtCompletion(
            ConnectionLease lease,
            long dispatchNanos,
            long completionNanos
    ) {
        long elapsedAtDispatch = Math.max(0L, dispatchNanos - lease.checkoutNanos());
        Long closeNanos = lease.closeNanos();
        boolean stillHeld = closeNanos == null || closeNanos > completionNanos;
        Long finalHold = closeNanos != null ? Math.max(0L, closeNanos - lease.checkoutNanos()) : null;

        long overlapStart = Math.max(dispatchNanos, lease.checkoutNanos());
        long overlapEnd = closeNanos != null ? Math.min(completionNanos, closeNanos) : completionNanos;
        long overlap = Math.max(0L, overlapEnd - overlapStart);

        return new ConnectionHoldSnapshot(
                lease.dataSourceAlias(),
                lease.connectionId(),
                elapsedAtDispatch,
                finalHold,
                overlap,
                stillHeld
        );
    }

    void markClosed(ConnectionLease lease, long closeNanos) {
        activeById.remove(lease.connectionId());
        recentlyClosedById.put(lease.connectionId(), lease);
        // Keep bounded memory for recently closed leases
        if (recentlyClosedById.size() > 512) {
            var it = recentlyClosedById.keySet().iterator();
            if (it.hasNext()) {
                it.next();
                it.remove();
            }
        }
    }

    public long nowNanos() {
        return System.nanoTime() + monotonicClockOffset.get();
    }

    /**
     * Represents one logical JDBC connection checkout from checkout until logical close.
     */
    public static final class ConnectionLease implements AutoCloseable {
        private final String connectionId;
        private final String dataSourceAlias;
        private final String transactionCorrId;
        private final long ownerThreadId;
        private final long checkoutNanos;
        private final ConnectionHoldTracker tracker;
        private final AtomicBoolean closed = new AtomicBoolean(false);
        private volatile Long closeNanos;

        ConnectionLease(
                String connectionId,
                String dataSourceAlias,
                String transactionCorrId,
                long ownerThreadId,
                long checkoutNanos,
                ConnectionHoldTracker tracker
        ) {
            this.connectionId = connectionId;
            this.dataSourceAlias = dataSourceAlias;
            this.transactionCorrId = transactionCorrId;
            this.ownerThreadId = ownerThreadId;
            this.checkoutNanos = checkoutNanos;
            this.tracker = tracker;
        }

        public String connectionId() {
            return connectionId;
        }

        public String dataSourceAlias() {
            return dataSourceAlias;
        }

        public String transactionCorrId() {
            return transactionCorrId;
        }

        public long ownerThreadId() {
            return ownerThreadId;
        }

        public long checkoutNanos() {
            return checkoutNanos;
        }

        public Long closeNanos() {
            return closeNanos;
        }

        public boolean isClosed() {
            return closed.get();
        }

        @Override
        public void close() {
            if (closed.compareAndSet(false, true)) {
                long now = tracker.nowNanos();
                this.closeNanos = now;
                tracker.markClosed(this, now);
            }
        }
    }
}
