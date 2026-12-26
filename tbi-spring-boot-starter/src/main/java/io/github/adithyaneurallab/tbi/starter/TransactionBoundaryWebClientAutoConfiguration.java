package io.github.adithyaneurallab.tbi.starter;

import io.github.adithyaneurallab.tbi.core.BoundaryInspector;
import io.github.adithyaneurallab.tbi.webclient.TransactionBoundaryWebClientFilter;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.web.reactive.function.client.WebClientCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.web.reactive.function.client.WebClient;

/**
 * Optional Spring Boot 3 auto-configuration registering {@link TransactionBoundaryWebClientFilter}
 * when {@code WebClient} and {@code tbi-webclient} are on the classpath.
 */
@AutoConfiguration(after = TransactionBoundaryInspectorAutoConfiguration.class)
@ConditionalOnClass({WebClient.class, TransactionBoundaryWebClientFilter.class})
@ConditionalOnBean(BoundaryInspector.class)
@ConditionalOnProperty(prefix = "tbi", name = "enabled", havingValue = "true", matchIfMissing = true)
public class TransactionBoundaryWebClientAutoConfiguration {

    @Bean
    public WebClientCustomizer tbiWebClientCustomizer(BoundaryInspector inspector) {
        return webClientBuilder -> webClientBuilder.filter(new TransactionBoundaryWebClientFilter(inspector));
    }
}
