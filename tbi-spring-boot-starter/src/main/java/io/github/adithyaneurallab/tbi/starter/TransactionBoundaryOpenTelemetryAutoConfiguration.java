package io.github.adithyaneurallab.tbi.starter;

import io.github.adithyaneurallab.tbi.core.spi.TraceContextProvider;
import io.github.adithyaneurallab.tbi.otel.OpenTelemetryTraceContextProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.core.env.Environment;

/**
 * Optional auto-configuration integrating OpenTelemetry read-only trace/span enrichment.
 */
@AutoConfiguration(before = TransactionBoundaryInspectorAutoConfiguration.class)
@ConditionalOnClass(OpenTelemetryTraceContextProvider.class)
public class TransactionBoundaryOpenTelemetryAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean(TraceContextProvider.class)
    public TraceContextProvider openTelemetryTraceContextProvider(Environment env) {
        String serviceName = env.getProperty("spring.application.name", "unknown-service");
        return new OpenTelemetryTraceContextProvider(serviceName);
    }
}
