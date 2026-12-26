package io.github.adithyaneurallab.tbi.webclient;

import io.github.adithyaneurallab.tbi.core.BoundaryInspector;
import io.github.adithyaneurallab.tbi.core.BoundaryInspector.InspectionHandle;
import io.github.adithyaneurallab.tbi.core.model.CallOutcome;
import io.github.adithyaneurallab.tbi.core.model.ClientType;
import io.github.adithyaneurallab.tbi.core.model.HttpCallRequest;
import io.github.adithyaneurallab.tbi.core.model.TransactionSnapshot;
import io.github.adithyaneurallab.tbi.core.policy.ExceptionClassifier;
import org.springframework.web.reactive.function.client.ClientRequest;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.ExchangeFilterFunction;
import org.springframework.web.reactive.function.client.ExchangeFunction;
import reactor.core.publisher.Mono;
import reactor.core.publisher.SignalType;

import java.util.Objects;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Reactive {@link ExchangeFilterFunction} for Spring {@code WebClient}.
 *
 * <p>Uses Reactor {@link reactor.util.context.ContextView} and Spring reactive transaction APIs
 * rather than thread-local state. Emits START on dispatch and COMPLETION on response, error,
 * timeout, or cancellation.
 */
public class TransactionBoundaryWebClientFilter implements ExchangeFilterFunction {

    public static final String ROUTE_TEMPLATE_ATTRIBUTE = "io.github.adithyaneurallab.tbi.routeTemplate";
    private static final String NESTED_CALL_CONTEXT_KEY = "io.github.adithyaneurallab.tbi.webclient.inScope";

    private final BoundaryInspector inspector;

    public TransactionBoundaryWebClientFilter(BoundaryInspector inspector) {
        this.inspector = Objects.requireNonNull(inspector, "inspector must not be null");
    }

    @Override
    public Mono<ClientResponse> filter(ClientRequest request, ExchangeFunction next) {
        return Mono.deferContextual(ctx -> {
            if (Boolean.TRUE.equals(ctx.getOrDefault(NESTED_CALL_CONTEXT_KEY, Boolean.FALSE))) {
                return next.exchange(request);
            }

            TransactionSnapshot txSnapshot = ReactiveTransactionContextEvaluator.evaluate(ctx);
            String method = request.method() != null ? request.method().name() : "UNKNOWN";
            String rawUri = request.url() != null ? request.url().toString() : "";
            String routeTemplate = extractRouteTemplate(request);

            InspectionHandle handle = inspector.beginCall(
                    new HttpCallRequest(ClientType.WEB_CLIENT, method, rawUri, routeTemplate),
                    txSnapshot,
                    Thread.currentThread().getId()
            );

            AtomicBoolean completed = new AtomicBoolean(false);

            return next.exchange(request)
                    .contextWrite(c -> c.put(NESTED_CALL_CONTEXT_KEY, Boolean.TRUE))
                    .doOnNext(response -> {
                        if (completed.compareAndSet(false, true)) {
                            handle.completeSuccess(response.statusCode().value());
                        }
                    })
                    .doOnError(err -> {
                        if (completed.compareAndSet(false, true)) {
                            CallOutcome outcome = ExceptionClassifier.classify(err);
                            handle.completeFailure(outcome, err);
                        }
                    })
                    .doFinally(signal -> {
                        if (signal == SignalType.CANCEL && completed.compareAndSet(false, true)) {
                            handle.complete(CallOutcome.CANCELLED, null, null);
                        } else if (completed.compareAndSet(false, true)) {
                            handle.complete(CallOutcome.UNKNOWN, null, null);
                        }
                    });
        });
    }

    private static String extractRouteTemplate(ClientRequest request) {
        Object attr = request.attribute(ROUTE_TEMPLATE_ATTRIBUTE).orElse(null);
        if (attr instanceof String s && !s.isBlank()) {
            return s;
        }
        Object springAttr = request.attribute("org.springframework.web.reactive.function.client.WebClient.uriTemplate")
                .orElse(null);
        if (springAttr instanceof String s && !s.isBlank()) {
            return s;
        }
        return null;
    }
}
