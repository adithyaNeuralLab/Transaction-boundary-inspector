package io.github.adithyaneurallab.tbi.starter;

import io.github.adithyaneurallab.tbi.micrometer.MicrometerBoundaryEventListener;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;

/**
 * Optional Spring Boot 3 auto-configuration registering Micrometer counters and timers
 * when {@link MeterRegistry} and {@code tbi-micrometer} are on the classpath.
 */
@AutoConfiguration(before = TransactionBoundaryInspectorAutoConfiguration.class)
@ConditionalOnClass({MeterRegistry.class, MicrometerBoundaryEventListener.class})
@ConditionalOnBean(MeterRegistry.class)
@ConditionalOnProperty(prefix = "tbi", name = "enabled", havingValue = "true", matchIfMissing = true)
public class TransactionBoundaryMicrometerAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public MicrometerBoundaryEventListener micrometerBoundaryEventListener(MeterRegistry registry) {
        return new MicrometerBoundaryEventListener(registry);
    }
}
