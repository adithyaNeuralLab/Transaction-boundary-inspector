package io.github.adithyaneurallab.tbi.starter;

import io.github.adithyaneurallab.tbi.core.BoundaryInspector;
import io.github.adithyaneurallab.tbi.core.report.StructuredJsonLogger;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;

class TransactionBoundaryInspectorAutoConfigurationTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(TransactionBoundaryInspectorAutoConfiguration.class));

    @Test
    void registersInspectorByDefault() {
        contextRunner.run(context -> {
            assertThat(context).hasSingleBean(BoundaryInspector.class);
            assertThat(context).hasSingleBean(StructuredJsonLogger.class);
        });
    }

    @Test
    void disablesAutoConfigurationWhenPropertyIsFalse() {
        contextRunner.withPropertyValues("tbi.enabled=false")
                .run(context -> assertThat(context).doesNotHaveBean(BoundaryInspector.class));
    }
}
