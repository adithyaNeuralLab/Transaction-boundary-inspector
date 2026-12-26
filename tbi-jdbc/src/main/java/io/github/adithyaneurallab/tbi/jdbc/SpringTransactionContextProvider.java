package io.github.adithyaneurallab.tbi.jdbc;

import io.github.adithyaneurallab.tbi.core.model.TransactionSnapshot;
import io.github.adithyaneurallab.tbi.core.spi.TransactionContextProvider;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.UUID;

/**
 * Spring imperative {@link TransactionContextProvider} backed by
 * {@link TransactionSynchronizationManager}.
 *
 * <p>Evaluates {@link TransactionSynchronizationManager#isActualTransactionActive()}, captures the
 * transaction name, read-only flag, and assigns an inspector-generated correlation ID bound as a
 * transaction synchronization resource so suspended and {@code REQUIRES_NEW} transactions receive
 * distinct correlation IDs automatically.
 *
 * <p><strong>Note:</strong> An active Spring transaction does <em>not</em> prove a JDBC
 * connection is checked out.
 */
public final class SpringTransactionContextProvider implements TransactionContextProvider {

    private static final Object CORRELATION_ID_KEY = new Object();

    @Override
    public TransactionSnapshot currentTransaction() {
        if (!TransactionSynchronizationManager.isActualTransactionActive()) {
            return TransactionSnapshot.inactive();
        }
        String name = TransactionSynchronizationManager.getCurrentTransactionName();
        boolean readOnly = TransactionSynchronizationManager.isCurrentTransactionReadOnly();
        String correlationId = getOrCreateCorrelationId();
        return TransactionSnapshot.active(name, readOnly, correlationId);
    }

    /**
     * Returns the correlation ID for the currently active transaction, or {@code null} when no
     * transaction is active. Creating a correlation ID binds it via
     * {@link TransactionSynchronizationManager} so Spring automatically suspends and restores it
     * across {@code REQUIRES_NEW} boundaries.
     */
    public String currentCorrelationIdIfActive() {
        if (!TransactionSynchronizationManager.isActualTransactionActive()) {
            return null;
        }
        return getOrCreateCorrelationId();
    }

    private String getOrCreateCorrelationId() {
        Object existing = TransactionSynchronizationManager.getResource(CORRELATION_ID_KEY);
        if (existing instanceof String id) {
            return id;
        }
        String newId = UUID.randomUUID().toString();
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.bindResource(CORRELATION_ID_KEY, newId);
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCompletion(int status) {
                    if (TransactionSynchronizationManager.hasResource(CORRELATION_ID_KEY)) {
                        TransactionSynchronizationManager.unbindResourceIfPossible(CORRELATION_ID_KEY);
                    }
                }
            });
        }
        return newId;
    }
}
