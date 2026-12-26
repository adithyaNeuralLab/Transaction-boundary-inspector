package io.github.adithyaneurallab.tbi.jdbc;

import com.zaxxer.hikari.HikariDataSource;
import com.zaxxer.hikari.HikariPoolMXBean;
import io.github.adithyaneurallab.tbi.core.model.PoolMetricsSnapshot;
import io.github.adithyaneurallab.tbi.core.spi.PoolMetricsProvider;

import javax.sql.DataSource;
import java.util.function.Function;

/**
 * Enhanced HikariCP pool metrics reader correlating active, idle, pending, maximum pool size,
 * and last observed acquisition latency while explicitly marking provenance as
 * {@link PoolMetricsSnapshot.Provenance#CONTEXTUAL}.
 *
 * <p>Does <strong>not</strong> claim causation between an observed HTTP call and pool exhaustion.
 */
public final class HikariPoolMetricsProvider implements PoolMetricsProvider {

    private final Function<String, DataSource> dataSourceLookup;

    public HikariPoolMetricsProvider(Function<String, DataSource> dataSourceLookup) {
        this.dataSourceLookup = dataSourceLookup;
    }

    @Override
    public PoolMetricsSnapshot snapshot(String dataSourceAlias) {
        if (dataSourceAlias == null || dataSourceLookup == null) {
            return null;
        }
        DataSource ds = dataSourceLookup.apply(dataSourceAlias);
        Long lastAcquireLatency = null;
        if (ds instanceof InspectingDataSource inspecting) {
            lastAcquireLatency = inspecting.getLastAcquireLatencyNanos();
            ds = inspecting.getDelegate();
        }
        if (ds instanceof HikariDataSource hikari) {
            HikariPoolMXBean pool = hikari.getHikariPoolMXBean();
            if (pool != null) {
                return new PoolMetricsSnapshot(
                        dataSourceAlias,
                        pool.getActiveConnections(),
                        pool.getIdleConnections(),
                        pool.getThreadsAwaitingConnection(),
                        pool.getTotalConnections(),
                        hikari.getMaximumPoolSize(),
                        lastAcquireLatency,
                        PoolMetricsSnapshot.Provenance.CONTEXTUAL
                );
            }
        }
        return null;
    }
}
