package io.github.adithyaneurallab.tbi.starter;

import io.github.adithyaneurallab.tbi.actuator.SpringApplicationEventAlertNotifier;
import io.github.adithyaneurallab.tbi.actuator.TbiDashboardController;
import io.github.adithyaneurallab.tbi.actuator.TransactionTimelinesEndpoint;
import io.github.adithyaneurallab.tbi.core.timeline.TransactionTimelineEngine;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;

/**
 * Optional auto-configuration registering Spring Boot Actuator timeline endpoint,
 * Spring ApplicationEvent alerting bridge, and lightweight HTML dashboard controller.
 */
@AutoConfiguration(after = TransactionBoundaryInspectorAutoConfiguration.class)
@ConditionalOnClass(TransactionTimelinesEndpoint.class)
@ConditionalOnBean(TransactionTimelineEngine.class)
@ConditionalOnProperty(prefix = "tbi", name = "enabled", havingValue = "true", matchIfMissing = true)
public class TransactionBoundaryActuatorAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public TransactionTimelinesEndpoint transactionTimelinesEndpoint(TransactionTimelineEngine timelineEngine) {
        return new TransactionTimelinesEndpoint(timelineEngine);
    }

    @Bean
    @ConditionalOnMissingBean
    public SpringApplicationEventAlertNotifier springApplicationEventAlertNotifier(ApplicationEventPublisher publisher) {
        return new SpringApplicationEventAlertNotifier(publisher);
    }

    @Bean
    @ConditionalOnMissingBean
    public TbiDashboardController tbiDashboardController() {
        return new TbiDashboardController();
    }
}
