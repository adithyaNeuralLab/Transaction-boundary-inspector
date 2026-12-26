package io.github.adithyaneurallab.tbi.core.policy;

import io.github.adithyaneurallab.tbi.core.config.InspectorConfig;
import io.github.adithyaneurallab.tbi.core.model.EvidenceLevel;
import io.github.adithyaneurallab.tbi.core.model.Severity;

/**
 * Evaluates configurable severity rules for outbound HTTP calls.
 *
 * <p>Severity communicates <em>risk</em>, not proof of pool exhaustion.
 */
public final class SeverityEvaluator {

    private SeverityEvaluator() {
    }

    public static Severity evaluate(
            EvidenceLevel evidenceLevel,
            Long httpDurationNanos,
            InspectorConfig config
    ) {
        return switch (evidenceLevel) {
            case INACTIVE, ASYNC_INDEPENDENT -> Severity.INFO;
            case UNKNOWN, ASYNC_INHERITED -> Severity.WARN;
            case TRANSACTION_ACTIVE -> Severity.WARN;
            case CONNECTION_HELD -> {
                if (httpDurationNanos != null
                        && httpDurationNanos >= config.connectionHeldThreshold().toNanos()) {
                    yield Severity.HIGH;
                }
                yield Severity.WARN;
            }
        };
    }

    public static boolean shouldBlockInStrictMode(EvidenceLevel evidenceLevel, InspectorConfig config) {
        if (!config.strictMode()) {
            return false;
        }
        return switch (evidenceLevel) {
            case CONNECTION_HELD -> config.strictModeBlockOnConnectionHeld();
            case TRANSACTION_ACTIVE, ASYNC_INHERITED -> config.strictModeBlockOnTransactionActive();
            case UNKNOWN -> config.strictModeBlockOnUnknown();
            case INACTIVE, ASYNC_INDEPENDENT -> false;
        };
    }
}
