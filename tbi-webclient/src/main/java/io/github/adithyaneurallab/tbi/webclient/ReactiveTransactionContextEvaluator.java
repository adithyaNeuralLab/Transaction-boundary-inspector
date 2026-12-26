package io.github.adithyaneurallab.tbi.webclient;

import io.github.adithyaneurallab.tbi.core.model.TransactionSnapshot;
import org.springframework.transaction.reactive.TransactionContext;
import org.springframework.transaction.reactive.TransactionSynchronizationManager;
import reactor.util.context.ContextView;

import java.util.UUID;

/**
 * Evaluates reactive transaction state using Reactor {@link ContextView} and Spring's reactive
 * transaction APIs — never relying on thread-local state.
 *
 * <p>When the Reactor context contains no {@link TransactionContext} or the reactive transaction
 * state cannot be conclusively verified, this helper reports {@link TransactionSnapshot#unknown(String)}
 * when requested rather than silently pretending the transaction is inactive.
 */
public final class ReactiveTransactionContextEvaluator {

    /** Optional Reactor context key for explicit correlation ID propagation. */
    public static final String CORRELATION_ID_CONTEXT_KEY = "io.github.adithyaneurallab.tbi.txCorrelationId";

    /** Optional Reactor context key indicating the caller explicitly opted into reactive TX inspection. */
    public static final String REACTIVE_TX_ACTIVE_KEY = "io.github.adithyaneurallab.tbi.reactiveTxActive";

    /** Optional Reactor context key carrying a reactive transaction name. */
    public static final String REACTIVE_TX_NAME_KEY = "io.github.adithyaneurallab.tbi.reactiveTxName";

    private ReactiveTransactionContextEvaluator() {
    }

    public static TransactionSnapshot evaluate(ContextView contextView) {
        if (contextView == null || contextView.isEmpty()) {
            return TransactionSnapshot.unknown(
                    "No Reactor context available; reactive transaction state cannot be confirmed without thread-local assumptions."
            );
        }

        // 1. Check Spring's reactive TransactionContext holder in Reactor Context
        if (contextView.hasKey(TransactionContext.class)) {
            TransactionContext txCtx = contextView.get(TransactionContext.class);
            try {
                TransactionSynchronizationManager tsm = new TransactionSynchronizationManager(txCtx);
                if (tsm.isActualTransactionActive()) {
                    String name = tsm.getCurrentTransactionName();
                    boolean readOnly = tsm.isCurrentTransactionReadOnly();
                    String corrId = contextView.getOrDefault(CORRELATION_ID_CONTEXT_KEY, UUID.randomUUID().toString());
                    return TransactionSnapshot.active(name, readOnly, corrId);
                }
                return TransactionSnapshot.inactive();
            } catch (Throwable ex) {
                return TransactionSnapshot.unknown(
                        "Failed to inspect Spring reactive TransactionContext: " + ex.getClass().getSimpleName()
                );
            }
        }

        // 2. Check explicit inspector context hint (useful for tests or custom reactive tx managers)
        if (contextView.hasKey(REACTIVE_TX_ACTIVE_KEY)) {
            Boolean active = contextView.get(REACTIVE_TX_ACTIVE_KEY);
            if (Boolean.TRUE.equals(active)) {
                String name = contextView.getOrDefault(REACTIVE_TX_NAME_KEY, "reactive-transaction");
                String corrId = contextView.getOrDefault(CORRELATION_ID_CONTEXT_KEY, UUID.randomUUID().toString());
                return TransactionSnapshot.active(name, false, corrId);
            }
            return TransactionSnapshot.inactive();
        }

        // 3. No TransactionContext present in Reactor Context -> report UNKNOWN explicitly
        return TransactionSnapshot.unknown(
                "Reactive TransactionContext not present in Reactor context; state reported as UNKNOWN rather than assumed inactive."
        );
    }
}
