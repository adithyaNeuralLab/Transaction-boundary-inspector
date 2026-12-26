package io.github.adithyaneurallab.tbi.starter;

import io.github.adithyaneurallab.tbi.core.BoundaryInspector;
import io.github.adithyaneurallab.tbi.core.config.InspectorConfig;
import io.github.adithyaneurallab.tbi.core.report.StructuredJsonLogger;
import io.github.adithyaneurallab.tbi.core.spi.BoundaryEventListener;
import io.github.adithyaneurallab.tbi.core.spi.PoolMetricsProvider;
import io.github.adithyaneurallab.tbi.core.spi.TraceContextProvider;
import io.github.adithyaneurallab.tbi.core.spi.TransactionContextProvider;
import io.github.adithyaneurallab.tbi.core.tracking.ConnectionHoldTracker;
import io.github.adithyaneurallab.tbi.http.TransactionBoundaryHttpInterceptor;
import io.github.adithyaneurallab.tbi.jdbc.DataSourceBeanPostProcessor;
import io.github.adithyaneurallab.tbi.jdbc.SpringTransactionContextProvider;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.web.client.RestClientCustomizer;
import org.springframework.boot.web.client.RestTemplateCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestTemplate;

import javax.sql.DataSource;
import java.util.ArrayList;
import java.util.List;

/**
 * Core Spring Boot 3 auto-configuration for Transaction Boundary Inspector.
 */
@AutoConfiguration
@EnableConfigurationProperties(TransactionBoundaryInspectorProperties.class)
@ConditionalOnProperty(prefix = "tbi", name = "enabled", havingValue = "true", matchIfMissing = true)
public class TransactionBoundaryInspectorAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public ConnectionHoldTracker connectionHoldTracker() {
        return new ConnectionHoldTracker();
    }

    @Bean
    @ConditionalOnMissingBean(SpringTransactionContextProvider.class)
    public SpringTransactionContextProvider springTransactionContextProvider() {
        return new SpringTransactionContextProvider();
    }

    @Bean
    @ConditionalOnMissingBean(TransactionContextProvider.class)
    public TransactionContextProvider transactionContextProvider(SpringTransactionContextProvider springProvider) {
        return springProvider;
    }

    @Bean
    @ConditionalOnMissingBean(TraceContextProvider.class)
    public TraceContextProvider traceContextProvider() {
        return TraceContextProvider.empty();
    }

    @Bean
    @ConditionalOnMissingBean(PoolMetricsProvider.class)
    public PoolMetricsProvider poolMetricsProvider() {
        return PoolMetricsProvider.none();
    }

    @Bean
    @ConditionalOnProperty(prefix = "tbi", name = "structured-json-logging", havingValue = "true", matchIfMissing = true)
    @ConditionalOnMissingBean(StructuredJsonLogger.class)
    public StructuredJsonLogger structuredJsonLogger() {
        return new StructuredJsonLogger();
    }

    @Bean
    @ConditionalOnMissingBean
    public BoundaryInspector boundaryInspector(
            TransactionBoundaryInspectorProperties properties,
            TransactionContextProvider txProvider,
            TraceContextProvider traceProvider,
            PoolMetricsProvider poolMetricsProvider,
            ConnectionHoldTracker tracker,
            ObjectProvider<BoundaryEventListener> listenersProvider
    ) {
        InspectorConfig config = properties.toConfig();
        List<BoundaryEventListener> listeners = new ArrayList<>();
        listenersProvider.orderedStream().forEach(listeners::add);
        return new BoundaryInspector(config, txProvider, traceProvider, poolMetricsProvider, tracker, listeners);
    }

    @Bean
    @ConditionalOnClass(DataSource.class)
    @ConditionalOnProperty(prefix = "tbi", name = "wrap-data-sources", havingValue = "true", matchIfMissing = true)
    public static DataSourceBeanPostProcessor tbiDataSourceBeanPostProcessor(
            ConnectionHoldTracker tracker,
            SpringTransactionContextProvider txProvider
    ) {
        return new DataSourceBeanPostProcessor(tracker, txProvider);
    }

    @Bean
    @ConditionalOnClass(RestTemplate.class)
    public RestTemplateCustomizer tbiRestTemplateCustomizer(BoundaryInspector inspector) {
        return restTemplate -> restTemplate.getInterceptors()
                .add(TransactionBoundaryHttpInterceptor.forRestTemplate(inspector));
    }

    @Bean
    @ConditionalOnClass(RestClient.class)
    public RestClientCustomizer tbiRestClientCustomizer(BoundaryInspector inspector) {
        return restClientBuilder -> restClientBuilder.requestInterceptor(
                TransactionBoundaryHttpInterceptor.forRestClient(inspector)
        );
    }
}
