package io.github.adithyaneurallab.tbi.jdbc;

import io.github.adithyaneurallab.tbi.core.tracking.ConnectionHoldTracker;
import io.github.adithyaneurallab.tbi.core.tracking.ConnectionHoldTracker.ConnectionLease;

import javax.sql.DataSource;
import java.io.PrintWriter;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.SQLFeatureNotSupportedException;
import java.util.Objects;
import java.util.logging.Logger;

/**
 * Optional delegating {@link DataSource} wrapper that tracks successful connection checkout and
 * logical {@link Connection#close()} using monotonic timestamps.
 *
 * <p>Design guarantees:
 * <ul>
 *     <li>Never acquires a connection solely for inspection.</li>
 *     <li>Respects lazy connection acquisition (records checkout only after delegate succeeds).</li>
 *     <li>Supports multiple DataSources via {@code dataSourceAlias}.</li>
 *     <li>Correlates leases with the current Spring transaction correlation ID when available.</li>
 *     <li>Tracks logical close idempotently and handles pooled connection reuse cleanly.</li>
 * </ul>
 */
public class InspectingDataSource implements DataSource {

    private final DataSource delegate;
    private final String dataSourceAlias;
    private final ConnectionHoldTracker tracker;
    private final SpringTransactionContextProvider txProvider;

    public InspectingDataSource(
            DataSource delegate,
            String dataSourceAlias,
            ConnectionHoldTracker tracker,
            SpringTransactionContextProvider txProvider
    ) {
        this.delegate = Objects.requireNonNull(delegate, "delegate DataSource must not be null");
        this.dataSourceAlias = (dataSourceAlias == null || dataSourceAlias.isBlank()) ? "default" : dataSourceAlias;
        this.tracker = Objects.requireNonNull(tracker, "ConnectionHoldTracker must not be null");
        this.txProvider = txProvider != null ? txProvider : new SpringTransactionContextProvider();
    }

    public DataSource getDelegate() {
        return delegate;
    }

    public String getDataSourceAlias() {
        return dataSourceAlias;
    }

    @Override
    public Connection getConnection() throws SQLException {
        Connection raw = delegate.getConnection();
        return wrapConnection(raw);
    }

    @Override
    public Connection getConnection(String username, String password) throws SQLException {
        Connection raw = delegate.getConnection(username, password);
        return wrapConnection(raw);
    }

    private Connection wrapConnection(Connection raw) {
        if (raw == null) {
            return null;
        }
        String corrId = txProvider.currentCorrelationIdIfActive();
        long threadId = Thread.currentThread().getId();
        ConnectionLease lease = tracker.onCheckout(dataSourceAlias, corrId, threadId);

        InvocationHandler handler = new ConnectionInvocationHandler(raw, lease);
        return (Connection) Proxy.newProxyInstance(
                Connection.class.getClassLoader(),
                new Class<?>[]{Connection.class},
                handler
        );
    }

    @Override
    public PrintWriter getLogWriter() throws SQLException {
        return delegate.getLogWriter();
    }

    @Override
    public void setLogWriter(PrintWriter out) throws SQLException {
        delegate.setLogWriter(out);
    }

    @Override
    public void setLoginTimeout(int seconds) throws SQLException {
        delegate.setLoginTimeout(seconds);
    }

    @Override
    public int getLoginTimeout() throws SQLException {
        return delegate.getLoginTimeout();
    }

    @Override
    public Logger getParentLogger() throws SQLFeatureNotSupportedException {
        return delegate.getParentLogger();
    }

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

        private ConnectionInvocationHandler(Connection target, ConnectionLease lease) {
            this.target = target;
            this.lease = lease;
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
                    lease.close();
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
                return method.invoke(target, args);
            } catch (InvocationTargetException ex) {
                throw ex.getTargetException();
            }
        }
    }
}
