package io.github.adithyaneurallab.tbi.core.model;

import java.time.Instant;
import java.util.List;
import java.util.Objects;

/**
 * Immutable event emitted by Transaction Boundary Inspector for an outbound HTTP call.
 */
public record BoundaryEvent(
        String eventId,
        String callId,
        EventPhase phase,
        Instant timestamp,
        TraceContext traceContext,
        String httpMethod,
        String destinationHost,
        String routeTemplate,
        ClientType clientType,
        TransactionSnapshot transaction,
        EvidenceLevel evidenceLevel,
        Severity severity,
        CallOutcome outcome,
        Integer httpStatusCode,
        String exceptionType,
        Long httpDurationNanos,
        String dataSourceAlias,
        ConnectionHoldSnapshot connectionHold,
        PoolMetricsSnapshot poolMetrics,
        List<StackFrameInfo> stackTrace,
        String recommendation,
        boolean strictModeBlocked
) {
    public BoundaryEvent {
        Objects.requireNonNull(eventId, "eventId must not be null");
        Objects.requireNonNull(callId, "callId must not be null");
        Objects.requireNonNull(phase, "phase must not be null");
        Objects.requireNonNull(timestamp, "timestamp must not be null");
        Objects.requireNonNull(clientType, "clientType must not be null");
        Objects.requireNonNull(transaction, "transaction must not be null");
        Objects.requireNonNull(evidenceLevel, "evidenceLevel must not be null");
        Objects.requireNonNull(severity, "severity must not be null");
        Objects.requireNonNull(outcome, "outcome must not be null");
        traceContext = traceContext != null ? traceContext : TraceContext.empty();
        stackTrace = stackTrace != null ? List.copyOf(stackTrace) : List.of();
    }

    public Double httpDurationMillis() {
        return httpDurationNanos != null ? httpDurationNanos / 1_000_000.0 : null;
    }
}
