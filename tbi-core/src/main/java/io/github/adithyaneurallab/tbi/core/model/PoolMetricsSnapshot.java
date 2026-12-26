package io.github.adithyaneurallab.tbi.core.model;

/**
 * Point-in-time pool metrics snapshot for correlation context only.
 *
 * <p><strong>Note:</strong> Pool metrics provide <em>contextual</em> visibility and do <em>not</em>
 * establish causation for pool exhaustion or latency.
 */
public record PoolMetricsSnapshot(
        String dataSourceAlias,
        int activeConnections,
        int idleConnections,
        int pendingThreads,
        int totalConnections,
        Integer maxConnections,
        Long lastAcquireLatencyNanos,
        Provenance provenance
) {
    /** Distinguishes contextual pool snapshots from statistical estimates and demonstrable ownership. */
    public enum Provenance {
        /** Point-in-time pool counters (does not prove which request owns which connection). */
        CONTEXTUAL,
        /** Statistical baseline or estimate derived from historical observations. */
        STATISTICAL,
        /** Directly observed checkout/close lifecycle from an instrumented DataSource. */
        DEMONSTRABLE
    }

    /** Backward-compatible v1.0.0 constructor. */
    public PoolMetricsSnapshot(
            String dataSourceAlias,
            int activeConnections,
            int idleConnections,
            int pendingThreads,
            int totalConnections,
            Integer maxConnections
    ) {
        this(dataSourceAlias, activeConnections, idleConnections, pendingThreads,
                totalConnections, maxConnections, null, Provenance.CONTEXTUAL);
    }
}
