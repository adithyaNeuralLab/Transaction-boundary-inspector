package io.github.adithyaneurallab.tbi.core.alert;

import io.github.adithyaneurallab.tbi.core.model.Severity;

import java.time.Instant;

/**
 * Extensible alert payload emitted for high-risk boundary events, anomalies, or timeline findings.
 */
public record AlertEvent(
        String alertId,
        String code,
        Severity severity,
        Instant timestamp,
        String correlationId,
        String title,
        String detail,
        String recommendation
) {
}
