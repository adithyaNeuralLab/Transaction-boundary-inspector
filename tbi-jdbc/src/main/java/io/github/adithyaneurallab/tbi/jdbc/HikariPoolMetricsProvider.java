package io.github.adithyaneurallab.tbi.jdbc;

import com.zaxxer.hikari.HikariDataSource;
import com.zaxxer.hikari.HikariPoolMXBean;
import io.github.adithyaneurallab.tbi.core.model.PoolMetricsSnapshot;
import io.github.adithyaneurallab.tbi.core.spi.PoolMetricsProvider;

import javax.sql.DataSource;
import java.util.function.Function;

/**
 * Optional HikariCP pool metrics reader for contextual correlation.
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
        if (ds instanceof InspectingDataSource inspecting) {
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
                        hikari.getMaximumPoolSize()
                );
            }
        }
        return null;
    }
}
