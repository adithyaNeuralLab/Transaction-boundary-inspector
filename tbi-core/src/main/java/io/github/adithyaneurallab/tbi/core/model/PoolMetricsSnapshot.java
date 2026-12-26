package io.github.adithyaneurallab.tbi.core.model;

/**
 * Point-in-time pool metrics snapshot for correlation context only.
 *
 * <p><strong>Note:</strong> Pool metrics provide contextual visibility and do <em>not</em>
 * establish causation for pool exhaustion or latency.
 */
public record PoolMetricsSnapshot(
        String dataSourceAlias,
        int activeConnections,
        int idleConnections,
        int pendingThreads,
        int totalConnections,
        Integer maxConnections
) {
}
