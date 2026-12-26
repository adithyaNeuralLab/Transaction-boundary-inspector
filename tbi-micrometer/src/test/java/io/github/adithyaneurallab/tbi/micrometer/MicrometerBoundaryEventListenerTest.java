package io.github.adithyaneurallab.tbi.micrometer;

import io.github.adithyaneurallab.tbi.core.BoundaryInspector;
import io.github.adithyaneurallab.tbi.core.config.InspectorConfig;
import io.github.adithyaneurallab.tbi.core.model.ClientType;
import io.github.adithyaneurallab.tbi.core.model.HttpCallRequest;
import io.github.adithyaneurallab.tbi.core.model.TransactionSnapshot;
import io.github.adithyaneurallab.tbi.core.tracking.ConnectionHoldTracker;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class MicrometerBoundaryEventListenerTest {

    @Test
    void recordsBoundedCountersAndTimers() {
        SimpleMeterRegistry registry = new SimpleMeterRegistry();
        var listener = new MicrometerBoundaryEventListener(registry);
        BoundaryInspector inspector = new BoundaryInspector(
                InspectorConfig.defaults(),
                () -> TransactionSnapshot.active("Test.tx", false, "tx-m"),
                null,
                null,
                new ConnectionHoldTracker(),
                List.of(listener)
        );

        inspector.beginCall(new HttpCallRequest(
                ClientType.REST_CLIENT, "POST", "https://api.example.com/orders/999", "/orders/{id}"
        )).completeSuccess(201);

        var counter = registry.find(MicrometerBoundaryEventListener.CALLS_COUNTER_NAME).counter();
        assertThat(counter).isNotNull();
        assertThat(counter.count()).isEqualTo(1.0);
        assertThat(counter.getId().getTag("client")).isEqualTo("REST_CLIENT");
        assertThat(counter.getId().getTag("evidence")).isEqualTo("TRANSACTION_ACTIVE");

        var timer = registry.find(MicrometerBoundaryEventListener.CALL_DURATION_TIMER_NAME).timer();
        assertThat(timer).isNotNull();
        assertThat(timer.count()).isEqualTo(1L);
    }
}
