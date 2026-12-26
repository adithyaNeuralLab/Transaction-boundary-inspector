package io.github.adithyaneurallab.tbi.jdbc;

import io.github.adithyaneurallab.tbi.core.tracking.ConnectionHoldTracker;
import org.springframework.beans.BeansException;
import org.springframework.beans.factory.config.BeanPostProcessor;

import javax.sql.DataSource;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Spring {@link BeanPostProcessor} that wraps {@link DataSource} beans in
 * {@link InspectingDataSource} while avoiding double wrapping.
 */
public class DataSourceBeanPostProcessor implements BeanPostProcessor {

    private final ConnectionHoldTracker tracker;
    private final SpringTransactionContextProvider txProvider;
    private final Map<String, DataSource> rawDataSources = new ConcurrentHashMap<>();

    public DataSourceBeanPostProcessor(
            ConnectionHoldTracker tracker,
            SpringTransactionContextProvider txProvider
    ) {
        this.tracker = tracker;
        this.txProvider = txProvider;
    }

    @Override
    public Object postProcessAfterInitialization(Object bean, String beanName) throws BeansException {
        if (bean instanceof DataSource ds && !(bean instanceof InspectingDataSource)) {
            rawDataSources.put(beanName, ds);
            return new InspectingDataSource(ds, beanName, tracker, txProvider);
        }
        return bean;
    }

    public DataSource getRawDataSource(String beanName) {
        return rawDataSources.get(beanName);
    }
}
