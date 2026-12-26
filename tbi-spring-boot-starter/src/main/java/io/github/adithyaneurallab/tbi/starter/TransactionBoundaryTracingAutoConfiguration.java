package io.github.adithyaneurallab.tbi.starter;

import io.github.adithyaneurallab.tbi.core.model.TraceContext;
import io.github.adithyaneurallab.tbi.core.spi.TraceContextProvider;
import io.micrometer.tracing.Span;
import io.micrometer.tracing.Tracer;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;

/**
 * Optional auto-configuration integrating Micrometer Tracing {@link Tracer} for trace/span IDs.
 */
@AutoConfiguration(before = TransactionBoundaryInspectorAutoConfiguration.class)
@ConditionalOnClass(Tracer.class)
@ConditionalOnBean(Tracer.class)
public class TransactionBoundaryTracingAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean(TraceContextProvider.class)
    public TraceContextProvider micrometerTraceContextProvider(Tracer tracer) {
        return () -> {
            Span span = tracer.currentSpan();
            if (span == null || span.context() == null) {
                return TraceContext.empty();
            }
            return new TraceContext(span.context().traceId(), span.context().spanId());
        };
    }
}
