package io.github.adithyaneurallab.tbi.core.model;

/**
 * Optional trace and span correlation identifiers when distributed tracing is available.
 */
public record TraceContext(String traceId, String spanId) {
    public static TraceContext empty() {
        return new TraceContext(null, null);
    }

    public boolean isPresent() {
        return (traceId != null && !traceId.isBlank()) || (spanId != null && !spanId.isBlank());
    }
}
