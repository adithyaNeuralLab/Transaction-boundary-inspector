package io.github.adithyaneurallab.tbi.core.model;

/**
 * Optional trace, span, parent span, and service correlation identifiers when distributed tracing
 * (Micrometer Tracing or OpenTelemetry) is available.
 *
 * <p>Preserves the 2-argument constructor for backward compatibility with v1.0.0.
 */
public record TraceContext(
        String traceId,
        String spanId,
        String parentSpanId,
        String serviceName
) {
    public TraceContext(String traceId, String spanId) {
        this(traceId, spanId, null, null);
    }

    public static TraceContext empty() {
        return new TraceContext(null, null, null, null);
    }

    public boolean isPresent() {
        return (traceId != null && !traceId.isBlank()) || (spanId != null && !spanId.isBlank());
    }
}
