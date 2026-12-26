package io.github.adithyaneurallab.tbi.core.model;

import java.util.Objects;

/**
 * Immutable snapshot of transaction metadata evaluated immediately before outbound HTTP dispatch.
 *
 * @param state             whether the transaction is active, inactive, or unknown
 * @param transactionName   Spring-assigned or custom transaction name (nullable)
 * @param readOnly          whether the active transaction is marked read-only (nullable if unknown)
 * @param correlationId     inspector-generated correlation ID unique to the transaction scope (nullable)
 * @param note              optional diagnostic note (e.g., why state is UNKNOWN)
 */
public record TransactionSnapshot(
        TxState state,
        String transactionName,
        Boolean readOnly,
        String correlationId,
        String note
) {
    public enum TxState {
        ACTIVE,
        INACTIVE,
        UNKNOWN
    }

    public TransactionSnapshot {
        Objects.requireNonNull(state, "state must not be null");
    }

    public static TransactionSnapshot inactive() {
        return new TransactionSnapshot(TxState.INACTIVE, null, null, null, null);
    }

    public static TransactionSnapshot active(String name, boolean readOnly, String correlationId) {
        return new TransactionSnapshot(TxState.ACTIVE, name, readOnly, correlationId, null);
    }

    public static TransactionSnapshot unknown(String note) {
        return new TransactionSnapshot(TxState.UNKNOWN, null, null, null, note);
    }

    public boolean isActive() {
        return state == TxState.ACTIVE;
    }

    public boolean isUnknown() {
        return state == TxState.UNKNOWN;
    }
}
