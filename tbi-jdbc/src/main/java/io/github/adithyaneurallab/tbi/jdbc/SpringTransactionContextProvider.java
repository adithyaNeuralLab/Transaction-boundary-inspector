package io.github.adithyaneurallab.tbi.jdbc;

import io.github.adithyaneurallab.tbi.core.anomaly.AnomalyDetector;
import io.github.adithyaneurallab.tbi.core.model.TransactionSnapshot;
import io.github.adithyaneurallab.tbi.core.spi.TransactionContextProvider;
import io.github.adithyaneurallab.tbi.core.timeline.TransactionTimeline.TimelineEvent;
import io.github.adithyaneurallab.tbi.core.timeline.TransactionTimelineEngine;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.UUID;

/**
 * Spring imperative {@link TransactionContextProvider} backed by
 * {@link TransactionSynchronizationManager}.
 *
 * <p>Records transaction begin, synchronization callbacks ({@code beforeCommit},
 * {@code afterCommit}, {@code afterCompletion}), and completion into the optional
 * {@link TransactionTimelineEngine} and {@link AnomalyDetector}.
 *
 * <p><strong>Note:</strong> An active Spring transaction does <em>not</em> prove a JDBC
 * connection is checked out.
 */
public final class SpringTransactionContextProvider implements TransactionContextProvider {

    private static final Object CORRELATION_ID_KEY = new Object();

    private volatile TransactionTimelineEngine timelineEngine;
    private volatile AnomalyDetector anomalyDetector;

    public SpringTransactionContextProvider() {
    }

    public SpringTransactionContextProvider(TransactionTimelineEngine timelineEngine, AnomalyDetector anomalyDetector) {
        this.timelineEngine = timelineEngine;
        this.anomalyDetector = anomalyDetector;
    }

    public void attachDiagnostics(TransactionTimelineEngine timelineEngine, AnomalyDetector anomalyDetector) {
        this.timelineEngine = timelineEngine;
        this.anomalyDetector = anomalyDetector;
    }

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
        String txName = TransactionSynchronizationManager.getCurrentTransactionName();
        boolean readOnly = TransactionSynchronizationManager.isCurrentTransactionReadOnly();

        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.bindResource(CORRELATION_ID_KEY, newId);
            TransactionTimelineEngine engine = this.timelineEngine;
            if (engine != null) {
                engine.onTransactionBegin(newId, txName, readOnly);
            }
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void suspend() {
                    if (TransactionSynchronizationManager.hasResource(CORRELATION_ID_KEY)) {
                        TransactionSynchronizationManager.unbindResourceIfPossible(CORRELATION_ID_KEY);
                    }
                }

                @Override
                public void resume() {
                    if (!TransactionSynchronizationManager.hasResource(CORRELATION_ID_KEY)) {
                        TransactionSynchronizationManager.bindResource(CORRELATION_ID_KEY, newId);
                    }
                }

                @Override
                public void beforeCommit(boolean ro) {
                    TransactionTimelineEngine te = timelineEngine;
                    if (te != null) {
                        te.onSynchronizationCallback(newId, TimelineEvent.Type.TX_SYNC_BEFORE_COMMIT, "beforeCommit(readOnly=" + ro + ")");
                    }
                }

                @Override
                public void afterCommit() {
                    TransactionTimelineEngine te = timelineEngine;
                    if (te != null) {
                        te.onSynchronizationCallback(newId, TimelineEvent.Type.TX_SYNC_AFTER_COMMIT, "afterCommit");
                    }
                }

                @Override
                public void afterCompletion(int status) {
                    String statusLabel = switch (status) {
                        case STATUS_COMMITTED -> "COMMITTED";
                        case STATUS_ROLLED_BACK -> "ROLLED_BACK";
                        default -> "UNKNOWN";
                    };
                    TransactionTimelineEngine te = timelineEngine;
                    if (te != null) {
                        te.onSynchronizationCallback(newId, TimelineEvent.Type.TX_SYNC_AFTER_COMPLETION, "afterCompletion(" + statusLabel + ")");
                        var finished = te.onTransactionComplete(newId, statusLabel);
                        AnomalyDetector ad = anomalyDetector;
                        if (finished != null && ad != null) {
                            ad.observe(AnomalyDetector.MetricKind.TRANSACTION_DURATION,
                                    txName != null ? txName : "anonymous-tx",
                                    finished.totalDurationNanos());
                        }
                    }
                    if (TransactionSynchronizationManager.hasResource(CORRELATION_ID_KEY)) {
                        TransactionSynchronizationManager.unbindResourceIfPossible(CORRELATION_ID_KEY);
                    }
                }
            });
        }
        return newId;
    }
}
