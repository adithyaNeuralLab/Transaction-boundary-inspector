package io.github.adithyaneurallab.tbi.core.policy;

import io.github.adithyaneurallab.tbi.core.model.CallOutcome;
import io.github.adithyaneurallab.tbi.core.model.EvidenceLevel;

/**
 * Provides practical, actionable recommendations without claiming unproven causation.
 */
public final class RecommendationEngine {

    private RecommendationEngine() {
    }

    public static String recommend(EvidenceLevel evidenceLevel, CallOutcome outcome) {
        return switch (evidenceLevel) {
            case CONNECTION_HELD -> {
                if (outcome == CallOutcome.TIMEOUT || outcome == CallOutcome.CANCELLED) {
                    yield "Move this remote HTTP call outside the database transaction boundary (or use an outbox/async step) where consistency requirements permit; a JDBC connection was demonstrably held while the call timed out or was cancelled.";
                }
                yield "Move this remote HTTP call outside the database transaction boundary where consistency requirements permit; a JDBC connection was demonstrably held during remote I/O, increasing connection hold duration and pool contention risk.";
            }
            case TRANSACTION_ACTIVE ->
                    "An active database transaction was open during this outbound HTTP call. Although no JDBC connection checkout was confirmed, move remote I/O outside the @Transactional method (e.g., programmatic TransactionTemplate or after-commit callback) where consistency requirements permit.";
            case ASYNC_INHERITED ->
                    "An asynchronous task executed with an explicitly inherited transaction correlation ID. Confirm it does not share a non-thread-safe JDBC connection or hold the parent transaction open.";
            case ASYNC_INDEPENDENT ->
                    "Asynchronous task executed independently without an active thread-local transaction.";
            case UNKNOWN ->
                    "Transaction state could not be verified reliably (for example, missing reactive context propagation). Confirm whether a reactive or imperative transaction wraps this call and propagate context explicitly.";
            case INACTIVE ->
                    "No active database transaction detected at dispatch time.";
        };
    }
}
