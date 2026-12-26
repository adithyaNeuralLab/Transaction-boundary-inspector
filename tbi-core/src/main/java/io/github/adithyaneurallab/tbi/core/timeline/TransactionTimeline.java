package io.github.adithyaneurallab.tbi.core.timeline;

import io.github.adithyaneurallab.tbi.core.model.CallOutcome;
import io.github.adithyaneurallab.tbi.core.model.EvidenceLevel;
import io.github.adithyaneurallab.tbi.core.model.Severity;

import java.time.Instant;
import java.util.List;

/**
 * Immutable timeline snapshot reconstructing the complete lifecycle of a single transaction.
 */
public record TransactionTimeline(
        String correlationId,
        String transactionName,
        Boolean readOnly,
        Instant startedAt,
        Instant completedAt,
        long startNanos,
        Long endNanos,
        long totalDurationNanos,
        boolean completed,
        boolean suspectedLeak,
        String status,
        int httpCallCount,
        int sqlExecutionCount,
        int connectionAcquireCount,
        int asyncTaskCount,
        List<TimelineEvent> events,
        List<DiagnosticFinding> findings,
        Severity highestSeverity
) {
    public record TimelineEvent(
            Type type,
            long monotonicNanos,
            long offsetFromStartNanos,
            Long durationNanos,
            String detail,
            String dataSourceAlias,
            EvidenceLevel evidenceLevel,
            CallOutcome outcome,
            Severity severity,
            Long threadId
    ) {
        public enum Type {
            TX_BEGIN,
            TX_COMMIT,
            TX_ROLLBACK,
            TX_COMPLETION,
            TX_SYNC_BEFORE_COMMIT,
            TX_SYNC_AFTER_COMMIT,
            TX_SYNC_AFTER_COMPLETION,
            CONNECTION_ACQUIRED,
            CONNECTION_RELEASED,
            SQL_EXECUTED,
            HTTP_START,
            HTTP_COMPLETE,
            ASYNC_SUBMITTED,
            ASYNC_STARTED,
            DIAGNOSTIC_FINDING
        }
    }

    public record DiagnosticFinding(
            String code,
            Severity severity,
            String summary,
            String evidenceDetail,
            String recommendation
    ) {
    }

    public double totalDurationMillis() {
        return totalDurationNanos / 1_000_000.0;
    }
}
