package io.github.adithyaneurallab.tbi.jdbc;

import io.github.adithyaneurallab.tbi.core.sanitize.RedactionPolicy;
import io.github.adithyaneurallab.tbi.core.timeline.TransactionTimelineEngine;
import io.github.adithyaneurallab.tbi.core.tracking.ConnectionHoldTracker;
import io.github.adithyaneurallab.tbi.core.tracking.ConnectionHoldTracker.ConnectionLease;

import javax.sql.DataSource;
import java.io.PrintWriter;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.sql.CallableStatement;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.SQLFeatureNotSupportedException;
import java.sql.Statement;
import java.util.Objects;
import java.util.logging.Logger;

/**
 * Delegating {@link DataSource} wrapper tracking successful connection checkout, acquisition
 * latency, logical {@link Connection#close()}, and optional SQL execution timing (with literal and
 * parameter redaction) using monotonic timestamps.
 *
 * <p>Never acquires connections solely for inspection, never records bound parameter values, and
 * records only sanitized SQL shapes when {@code sqlTimingEnabled} is true.
 */
public class InspectingDataSource implements DataSource {

    private final DataSource delegate;
    private final String dataSourceAlias;
    private final ConnectionHoldTracker tracker;
    private final SpringTransactionContextProvider txProvider;
    private final boolean sqlTimingEnabled;
    private final RedactionPolicy redactionPolicy;
    private volatile TransactionTimelineEngine timelineEngine;
    private volatile Long lastAcquireLatencyNanos;

    public InspectingDataSource(
            DataSource delegate,
            String dataSourceAlias,
            ConnectionHoldTracker tracker,
            SpringTransactionContextProvider txProvider
    ) {
        this(delegate, dataSourceAlias, tracker, txProvider, true, RedactionPolicy.defaults(), null);
    }

    public InspectingDataSource(
            DataSource delegate,
            String dataSourceAlias,
            ConnectionHoldTracker tracker,
            SpringTransactionContextProvider txProvider,
            boolean sqlTimingEnabled,
            RedactionPolicy redactionPolicy,
            TransactionTimelineEngine timelineEngine
    ) {
        this.delegate = Objects.requireNonNull(delegate, "delegate DataSource must not be null");
        this.dataSourceAlias = (dataSourceAlias == null || dataSourceAlias.isBlank()) ? "default" : dataSourceAlias;
        this.tracker = Objects.requireNonNull(tracker, "ConnectionHoldTracker must not be null");
        this.txProvider = txProvider != null ? txProvider : new SpringTransactionContextProvider();
        this.sqlTimingEnabled = sqlTimingEnabled;
        this.redactionPolicy = redactionPolicy != null ? redactionPolicy : RedactionPolicy.defaults();
        this.timelineEngine = timelineEngine;
    }

    public void attachTimelineEngine(TransactionTimelineEngine timelineEngine) {
        this.timelineEngine = timelineEngine;
    }

    public DataSource getDelegate() {
        return delegate;
    }

    public String getDataSourceAlias() {
        return dataSourceAlias;
    }

    public Long getLastAcquireLatencyNanos() {
        return lastAcquireLatencyNanos;
    }

    @Override
    public Connection getConnection() throws SQLException {
        long start = System.nanoTime();
        Connection raw = delegate.getConnection();
        long acquireLatency = Math.max(0L, System.nanoTime() - start);
        this.lastAcquireLatencyNanos = acquireLatency;
        return wrapConnection(raw, acquireLatency);
    }

    @Override
    public Connection getConnection(String username, String password) throws SQLException {
        long start = System.nanoTime();
        Connection raw = delegate.getConnection(username, password);
        long acquireLatency = Math.max(0L, System.nanoTime() - start);
        this.lastAcquireLatencyNanos = acquireLatency;
        return wrapConnection(raw, acquireLatency);
    }

    private Connection wrapConnection(Connection raw, long acquireLatencyNanos) {
        if (raw == null) {
            return null;
        }
        String corrId = txProvider.currentCorrelationIdIfActive();
        long threadId = Thread.currentThread().getId();
        ConnectionLease lease = tracker.onCheckout(dataSourceAlias, corrId, threadId);
        TransactionTimelineEngine engine = this.timelineEngine;
        if (engine != null && corrId != null) {
            engine.onConnectionAcquired(corrId, dataSourceAlias, lease.connectionId(), acquireLatencyNanos);
        }

        InvocationHandler handler = new ConnectionInvocationHandler(
                raw, lease, dataSourceAlias, corrId, sqlTimingEnabled, redactionPolicy, timelineEngine
        );
        return (Connection) Proxy.newProxyInstance(
                Connection.class.getClassLoader(),
                new Class<?>[]{Connection.class},
                handler
        );
    }

    @Override
    public PrintWriter getLogWriter() throws SQLException { return delegate.getLogWriter(); }
    @Override
    public void setLogWriter(PrintWriter out) throws SQLException { delegate.setLogWriter(out); }
    @Override
    public void setLoginTimeout(int seconds) throws SQLException { delegate.setLoginTimeout(seconds); }
    @Override
    public int getLoginTimeout() throws SQLException { return delegate.getLoginTimeout(); }
    @Override
    public Logger getParentLogger() throws SQLFeatureNotSupportedException { return delegate.getParentLogger(); }

    @Override
    public <T> T unwrap(Class<T> iface) throws SQLException {
        if (iface.isInstance(this)) {
            return iface.cast(this);
        }
        return delegate.unwrap(iface);
    }

    @Override
    public boolean isWrapperFor(Class<?> iface) throws SQLException {
        return iface.isInstance(this) || delegate.isWrapperFor(iface);
    }

    private static final class ConnectionInvocationHandler implements InvocationHandler {
        private final Connection target;
        private final ConnectionLease lease;
        private final String dataSourceAlias;
        private final String corrId;
        private final boolean sqlTimingEnabled;
        private final RedactionPolicy redactionPolicy;
        private final TransactionTimelineEngine timelineEngine;

        private ConnectionInvocationHandler(
                Connection target,
                ConnectionLease lease,
                String dataSourceAlias,
                String corrId,
                boolean sqlTimingEnabled,
                RedactionPolicy redactionPolicy,
                TransactionTimelineEngine timelineEngine
        ) {
            this.target = target;
            this.lease = lease;
            this.dataSourceAlias = dataSourceAlias;
            this.corrId = corrId;
            this.sqlTimingEnabled = sqlTimingEnabled;
            this.redactionPolicy = redactionPolicy;
            this.timelineEngine = timelineEngine;
        }

        @Override
        public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
            String name = method.getName();
            if ("close".equals(name) && (args == null || args.length == 0)) {
                try {
                    return method.invoke(target, args);
                } catch (InvocationTargetException ex) {
                    throw ex.getTargetException();
                } finally {
                    long holdNanos = Math.max(0L, System.nanoTime() - lease.checkoutNanos());
                    lease.close();
                    if (timelineEngine != null && corrId != null) {
                        timelineEngine.onConnectionReleased(corrId, dataSourceAlias, lease.connectionId(), holdNanos);
                    }
                }
            }
            if ("equals".equals(name) && args != null && args.length == 1) {
                return proxy == args[0];
            }
            if ("hashCode".equals(name) && (args == null || args.length == 0)) {
                return System.identityHashCode(proxy);
            }
            if ("toString".equals(name) && (args == null || args.length == 0)) {
                return "InspectingConnection[" + lease.connectionId() + "]";
            }

            try {
                Object result = method.invoke(target, args);
                if (sqlTimingEnabled && timelineEngine != null && corrId != null) {
                    if ("prepareStatement".equals(name) && result instanceof PreparedStatement ps && args != null && args.length > 0 && args[0] instanceof String sql) {
                        return wrapStatement(ps, PreparedStatement.class, redactionPolicy.sanitizeSql(sql));
                    }
                    if ("prepareCall".equals(name) && result instanceof CallableStatement cs && args != null && args.length > 0 && args[0] instanceof String sql) {
                        return wrapStatement(cs, CallableStatement.class, redactionPolicy.sanitizeSql(sql));
                    }
                    if ("createStatement".equals(name) && result instanceof Statement st) {
                        return wrapStatement(st, Statement.class, null);
                    }
                }
                return result;
            } catch (InvocationTargetException ex) {
                throw ex.getTargetException();
            }
        }

        private Object wrapStatement(Statement stmt, Class<?> iface, String preparedSql) {
            InvocationHandler handler = (proxy, method, args) -> {
                String mName = method.getName();
                boolean isExec = "execute".equals(mName) || "executeQuery".equals(mName)
                        || "executeUpdate".equals(mName) || "executeLargeUpdate".equals(mName)
                        || "executeBatch".equals(mName);
                if (!isExec) {
                    try {
                        return method.invoke(stmt, args);
                    } catch (InvocationTargetException ex) {
                        throw ex.getTargetException();
                    }
                }
                String sql = preparedSql;
                if (sql == null && args != null && args.length > 0 && args[0] instanceof String rawSql) {
                    sql = redactionPolicy.sanitizeSql(rawSql);
                }
                long start = System.nanoTime();
                try {
                    return method.invoke(stmt, args);
                } catch (InvocationTargetException ex) {
                    throw ex.getTargetException();
                } finally {
                    long duration = Math.max(0L, System.nanoTime() - start);
                    timelineEngine.onSqlExecuted(corrId, dataSourceAlias, sql != null ? sql : "SQL_BATCH", duration);
                }
            };
            return Proxy.newProxyInstance(iface.getClassLoader(), new Class<?>[]{iface}, handler);
        }
    }
}
