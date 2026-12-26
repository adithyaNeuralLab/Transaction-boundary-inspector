package io.github.adithyaneurallab.tbi.http;

import io.github.adithyaneurallab.tbi.core.BoundaryInspector;
import io.github.adithyaneurallab.tbi.core.config.InspectorConfig;
import io.github.adithyaneurallab.tbi.core.model.BoundaryEvent;
import io.github.adithyaneurallab.tbi.core.model.CallOutcome;
import io.github.adithyaneurallab.tbi.core.model.ClientType;
import io.github.adithyaneurallab.tbi.core.model.EventPhase;
import io.github.adithyaneurallab.tbi.core.model.TransactionSnapshot;
import io.github.adithyaneurallab.tbi.core.tracking.ConnectionHoldTracker;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.mock.http.client.MockClientHttpRequest;
import org.springframework.mock.http.client.MockClientHttpResponse;

import java.io.IOException;
import java.net.SocketTimeoutException;
import java.net.URI;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TransactionBoundaryHttpInterceptorTest {

    @Test
    void deduplicatesNestedCallsWithoutSuppressingRetries() throws IOException {
        List<BoundaryEvent> events = new CopyOnWriteArrayList<>();
        BoundaryInspector inspector = new BoundaryInspector(
                InspectorConfig.defaults(),
                () -> TransactionSnapshot.active("Test.nested", false, "tx-nested"),
                null,
                null,
                new ConnectionHoldTracker(),
                List.of(events::add)
        );

        var outer = TransactionBoundaryHttpInterceptor.forRestClient(inspector);
        var inner = TransactionBoundaryHttpInterceptor.forRestTemplate(inspector);

        var req = new MockClientHttpRequest(HttpMethod.GET, URI.create("https://api.example.com/items/1"));

        // Nested call inside outer call -> deduplicated (only 1 START + 1 COMPLETION)
        ClientHttpResponse resp1 = outer.intercept(req, new byte[0], (r, b) ->
                inner.intercept(r, b, (r2, b2) -> new MockClientHttpResponse(new byte[0], HttpStatus.OK)));
        assertThat(resp1.getStatusCode()).isEqualTo(HttpStatus.OK);

        // Distinct retry attempt -> NOT suppressed (adds another START + COMPLETION)
        ClientHttpResponse resp2 = outer.intercept(req, new byte[0], (r, b) ->
                new MockClientHttpResponse(new byte[0], HttpStatus.OK));
        assertThat(resp2.getStatusCode()).isEqualTo(HttpStatus.OK);

        long starts = events.stream().filter(e -> e.phase() == EventPhase.START).count();
        assertThat(starts).isEqualTo(2);
    }

    @Test
    void classifiesTimeoutWithoutLeakingSensitiveExceptionMessage() {
        List<BoundaryEvent> events = new CopyOnWriteArrayList<>();
        BoundaryInspector inspector = new BoundaryInspector(
                InspectorConfig.defaults(),
                () -> TransactionSnapshot.active("Test.timeout", false, "tx-timeout"),
                null,
                null,
                new ConnectionHoldTracker(),
                List.of(events::add)
        );

        var interceptor = TransactionBoundaryHttpInterceptor.forRestTemplate(inspector);
        var req = new MockClientHttpRequest(HttpMethod.POST, URI.create("https://api.example.com/pay"));

        assertThatThrownBy(() -> interceptor.intercept(req, new byte[0], (r, b) -> {
            throw new SocketTimeoutException("secret bearer token leaked here");
        })).isInstanceOf(SocketTimeoutException.class);

        BoundaryEvent completion = events.get(1);
        assertThat(completion.outcome()).isEqualTo(CallOutcome.TIMEOUT);
        assertThat(completion.exceptionType()).isEqualTo(SocketTimeoutException.class.getName());
        assertThat(completion.clientType()).isEqualTo(ClientType.REST_TEMPLATE);
    }
}
