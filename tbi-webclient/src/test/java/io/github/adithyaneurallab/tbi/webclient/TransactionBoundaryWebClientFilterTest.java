package io.github.adithyaneurallab.tbi.webclient;

import io.github.adithyaneurallab.tbi.core.BoundaryInspector;
import io.github.adithyaneurallab.tbi.core.config.InspectorConfig;
import io.github.adithyaneurallab.tbi.core.model.BoundaryEvent;
import io.github.adithyaneurallab.tbi.core.model.CallOutcome;
import io.github.adithyaneurallab.tbi.core.model.EventPhase;
import io.github.adithyaneurallab.tbi.core.model.EvidenceLevel;
import io.github.adithyaneurallab.tbi.core.tracking.ConnectionHoldTracker;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.web.reactive.function.client.ClientRequest;
import org.springframework.web.reactive.function.client.ClientResponse;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import java.net.URI;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.assertj.core.api.Assertions.assertThat;

class TransactionBoundaryWebClientFilterTest {

    @Test
    void reportsUnknownWhenReactorTransactionContextIsAbsent() {
        List<BoundaryEvent> events = new CopyOnWriteArrayList<>();
        BoundaryInspector inspector = new BoundaryInspector(
                InspectorConfig.defaults(),
                null,
                null,
                null,
                new ConnectionHoldTracker(),
                List.of(events::add)
        );
        var filter = new TransactionBoundaryWebClientFilter(inspector);
        ClientRequest req = ClientRequest.create(HttpMethod.GET, URI.create("https://api.example.com/data")).build();

        StepVerifier.create(filter.filter(req, r -> Mono.just(ClientResponse.create(HttpStatus.OK).build())))
                .assertNext(resp -> assertThat(resp.statusCode()).isEqualTo(HttpStatus.OK))
                .verifyComplete();

        assertThat(events).hasSize(2);
        assertThat(events.get(0).evidenceLevel()).isEqualTo(EvidenceLevel.UNKNOWN);
        assertThat(events.get(1).outcome()).isEqualTo(CallOutcome.SUCCESS);
    }

    @Test
    void detectsActiveReactiveTransactionFromContextAndTracksCancellation() {
        List<BoundaryEvent> events = new CopyOnWriteArrayList<>();
        BoundaryInspector inspector = new BoundaryInspector(
                InspectorConfig.defaults(),
                null,
                null,
                null,
                new ConnectionHoldTracker(),
                List.of(events::add)
        );
        var filter = new TransactionBoundaryWebClientFilter(inspector);
        ClientRequest req = ClientRequest.create(HttpMethod.GET, URI.create("https://api.example.com/slow")).build();

        Mono<ClientResponse> mono = filter.filter(req, r -> Mono.delay(Duration.ofSeconds(5))
                        .thenReturn(ClientResponse.create(HttpStatus.OK).build()))
                .contextWrite(ctx -> ctx
                        .put(ReactiveTransactionContextEvaluator.REACTIVE_TX_ACTIVE_KEY, Boolean.TRUE)
                        .put(ReactiveTransactionContextEvaluator.REACTIVE_TX_NAME_KEY, "ReactiveOrderService.save"));

        StepVerifier.create(mono)
                .thenAwait(Duration.ofMillis(20))
                .thenCancel()
                .verify();

        assertThat(events).hasSize(2);
        assertThat(events.get(0).phase()).isEqualTo(EventPhase.START);
        assertThat(events.get(0).evidenceLevel()).isEqualTo(EvidenceLevel.TRANSACTION_ACTIVE);
        assertThat(events.get(0).transaction().transactionName()).isEqualTo("ReactiveOrderService.save");
        assertThat(events.get(1).outcome()).isEqualTo(CallOutcome.CANCELLED);
    }
}
