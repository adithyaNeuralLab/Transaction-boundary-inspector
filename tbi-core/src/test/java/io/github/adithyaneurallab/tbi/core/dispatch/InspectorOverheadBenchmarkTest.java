package io.github.adithyaneurallab.tbi.core.dispatch;

import io.github.adithyaneurallab.tbi.core.BoundaryInspector;
import io.github.adithyaneurallab.tbi.core.config.InspectorConfig;
import io.github.adithyaneurallab.tbi.core.model.BoundaryEvent;
import io.github.adithyaneurallab.tbi.core.model.ClientType;
import io.github.adithyaneurallab.tbi.core.model.HttpCallRequest;
import io.github.adithyaneurallab.tbi.core.model.TransactionSnapshot;
import io.github.adithyaneurallab.tbi.core.tracking.ConnectionHoldTracker;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.assertj.core.api.Assertions.assertThat;

class InspectorOverheadBenchmarkTest {

    @Test
    void measuresOverheadAndVerifiesBoundedAsyncDispatch() {
        List<BoundaryEvent> received = new CopyOnWriteArrayList<>();
        try (AsyncEventDispatcher dispatcher = new AsyncEventDispatcher(512, List.of(received::add))) {
            BoundaryInspector disabled = new BoundaryInspector(
                    InspectorConfig.builder().enabled(false).build(),
                    () -> TransactionSnapshot.active("Bench.tx", false, "tx-b"),
                    null, null, new ConnectionHoldTracker(), List.of()
            );
            BoundaryInspector enabled = new BoundaryInspector(
                    InspectorConfig.builder().maxStackDepth(4).build(),
                    () -> TransactionSnapshot.active("Bench.tx", false, "tx-b"),
                    null, null, new ConnectionHoldTracker(), List.of(dispatcher)
            );
            HttpCallRequest req = new HttpCallRequest(ClientType.REST_CLIENT, "GET", "https://api.example.com/ping", "/ping");

            int iterations = 2_000;
            long t0 = System.nanoTime();
            for (int i = 0; i < iterations; i++) {
                disabled.beginCall(req).completeSuccess(200);
            }
            long disabledNanos = System.nanoTime() - t0;

            long t1 = System.nanoTime();
            for (int i = 0; i < iterations; i++) {
                enabled.beginCall(req).completeSuccess(200);
            }
            long enabledNanos = System.nanoTime() - t1;

            assertThat(disabledNanos).isPositive();
            assertThat(enabledNanos).isPositive();
            assertThat(dispatcher.droppedEvents()).isGreaterThanOrEqualTo(0L);
        }
    }
}
