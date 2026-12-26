package io.github.adithyaneurallab.tbi.core;

import io.github.adithyaneurallab.tbi.core.config.InspectorConfig;
import io.github.adithyaneurallab.tbi.core.model.BoundaryEvent;
import io.github.adithyaneurallab.tbi.core.model.CallOutcome;
import io.github.adithyaneurallab.tbi.core.model.ClientType;
import io.github.adithyaneurallab.tbi.core.model.EventPhase;
import io.github.adithyaneurallab.tbi.core.model.EvidenceLevel;
import io.github.adithyaneurallab.tbi.core.model.HttpCallRequest;
import io.github.adithyaneurallab.tbi.core.model.Severity;
import io.github.adithyaneurallab.tbi.core.model.TransactionBoundaryViolationException;
import io.github.adithyaneurallab.tbi.core.model.TransactionSnapshot;
import io.github.adithyaneurallab.tbi.core.report.StructuredJsonLogger;
import io.github.adithyaneurallab.tbi.core.tracking.ConnectionHoldTracker;
import io.github.adithyaneurallab.tbi.core.tracking.ConnectionHoldTracker.ConnectionLease;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class BoundaryInspectorTest {

    @Test
    void detectsActiveTransactionWithoutHeldConnection() {
        List<BoundaryEvent> events = new CopyOnWriteArrayList<>();
        BoundaryInspector inspector = new BoundaryInspector(
                InspectorConfig.defaults(),
                () -> TransactionSnapshot.active("OrderService.create", false, "tx-1"),
                null,
                null,
                new ConnectionHoldTracker(),
                List.of(events::add)
        );

        var handle = inspector.beginCall(new HttpCallRequest(
                ClientType.REST_CLIENT, "POST", "https://api.example.com/orders/42?token=secret", "/orders/{id}"
        ));
        handle.completeSuccess(201);

        assertThat(events).hasSize(2);
        assertThat(events.get(0).phase()).isEqualTo(EventPhase.START);
        assertThat(events.get(0).evidenceLevel()).isEqualTo(EvidenceLevel.TRANSACTION_ACTIVE);
        assertThat(events.get(0).severity()).isEqualTo(Severity.WARN);
        assertThat(events.get(0).destinationHost()).isEqualTo("api.example.com");
        assertThat(events.get(0).routeTemplate()).isEqualTo("/orders/{id}");
        assertThat(events.get(1).phase()).isEqualTo(EventPhase.COMPLETION);
        assertThat(events.get(1).outcome()).isEqualTo(CallOutcome.SUCCESS);
        assertThat(events.get(1).httpStatusCode()).isEqualTo(201);
        assertThat(StructuredJsonLogger.toJson(events.get(1))).doesNotContain("secret");
    }

    @Test
    void escalatesToHighWhenConnectionHeldExceedsThreshold() throws InterruptedException {
        List<BoundaryEvent> events = new CopyOnWriteArrayList<>();
        ConnectionHoldTracker tracker = new ConnectionHoldTracker();
        BoundaryInspector inspector = new BoundaryInspector(
                InspectorConfig.builder().connectionHeldThreshold(Duration.ofMillis(10)).build(),
                () -> TransactionSnapshot.active("PaymentService.pay", false, "tx-held"),
                null,
                null,
                tracker,
                List.of(events::add)
        );

        try (ConnectionLease lease = tracker.onCheckout("primary", "tx-held", Thread.currentThread().getId())) {
            var handle = inspector.beginCall(new HttpCallRequest(
                    ClientType.REST_TEMPLATE, "GET", "https://pay.example.com/status/123", null
            ));
            Thread.sleep(25);
            handle.completeSuccess(200);
        }

        BoundaryEvent completion = events.get(1);
        assertThat(completion.evidenceLevel()).isEqualTo(EvidenceLevel.CONNECTION_HELD);
        assertThat(completion.severity()).isEqualTo(Severity.HIGH);
        assertThat(completion.dataSourceAlias()).isEqualTo("primary");
        assertThat(completion.connectionHold()).isNotNull();
        assertThat(completion.connectionHold().elapsedHoldNanosAtDispatch()).isNotNull();
        assertThat(completion.connectionHold().overlapNanos()).isPositive();
        assertThat(completion.connectionHold().stillHeldAtCompletion()).isTrue();
    }

    @Test
    void strictModeBlocksBeforeDispatch() {
        List<BoundaryEvent> events = new CopyOnWriteArrayList<>();
        BoundaryInspector inspector = new BoundaryInspector(
                InspectorConfig.builder().strictMode(true).build(),
                () -> TransactionSnapshot.active("OrderService.strict", false, "tx-strict"),
                null,
                null,
                new ConnectionHoldTracker(),
                List.of(events::add)
        );

        assertThatThrownBy(() -> inspector.beginCall(new HttpCallRequest(
                ClientType.REST_CLIENT, "POST", "https://api.example.com/charge", "/charge"
        ))).isInstanceOf(TransactionBoundaryViolationException.class);

        assertThat(events).hasSize(1);
        assertThat(events.get(0).strictModeBlocked()).isTrue();
        assertThat(events.get(0).outcome()).isEqualTo(CallOutcome.BLOCKED);
    }

    @Test
    void listenerFailureDoesNotBreakApplication() {
        List<BoundaryEvent> events = new CopyOnWriteArrayList<>();
        BoundaryInspector inspector = new BoundaryInspector(
                InspectorConfig.defaults(),
                () -> TransactionSnapshot.active("Safe.tx", true, "tx-safe"),
                null,
                null,
                new ConnectionHoldTracker(),
                List.of(
                        e -> { throw new IllegalStateException("listener boom"); },
                        events::add
                )
        );

        var handle = inspector.beginCall(new HttpCallRequest(
                ClientType.REST_CLIENT, "GET", "https://api.example.com/ping", "/ping"
        ));
        handle.completeSuccess(200);

        assertThat(events).hasSize(2);
    }
}
