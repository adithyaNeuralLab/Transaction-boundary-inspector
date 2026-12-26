package io.github.adithyaneurallab.tbi.core.spi;

import io.github.adithyaneurallab.tbi.core.model.PoolMetricsSnapshot;

/**
 * Optional SPI for capturing point-in-time connection pool metrics for correlation only.
 */
@FunctionalInterface
public interface PoolMetricsProvider {
    PoolMetricsSnapshot snapshot(String dataSourceAlias);

    static PoolMetricsProvider none() {
        return alias -> null;
    }
}
