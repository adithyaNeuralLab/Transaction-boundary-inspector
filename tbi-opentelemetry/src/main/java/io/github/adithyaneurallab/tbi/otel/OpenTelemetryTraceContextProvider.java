package io.github.adithyaneurallab.tbi.otel;

import io.github.adithyaneurallab.tbi.core.model.TraceContext;
import io.github.adithyaneurallab.tbi.core.spi.TraceContextProvider;
import io.opentelemetry.api.trace.Span;
import io.opentelemetry.api.trace.SpanContext;

/**
 * Read-only OpenTelemetry {@link TraceContextProvider} that enriches events with trace ID,
 * span ID, optional parent span ID, and service name without creating duplicate spans or
 * modifying active tracing context.
 */
public final class OpenTelemetryTraceContextProvider implements TraceContextProvider {

    private final String serviceName;

    public OpenTelemetryTraceContextProvider(String serviceName) {
        this.serviceName = serviceName;
    }

    @Override
    public TraceContext currentTrace() {
        try {
            Span current = Span.current();
            if (current == null) {
                return TraceContext.empty();
            }
            SpanContext ctx = current.getSpanContext();
            if (ctx == null || !ctx.isValid()) {
                return TraceContext.empty();
            }
            return new TraceContext(ctx.getTraceId(), ctx.getSpanId(), null, serviceName);
        } catch (Throwable ex) {
            return TraceContext.empty();
        }
    }
}
