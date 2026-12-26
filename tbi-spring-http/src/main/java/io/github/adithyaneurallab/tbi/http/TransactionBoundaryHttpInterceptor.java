package io.github.adithyaneurallab.tbi.http;

import io.github.adithyaneurallab.tbi.core.BoundaryInspector;
import io.github.adithyaneurallab.tbi.core.BoundaryInspector.InspectionHandle;
import io.github.adithyaneurallab.tbi.core.model.CallOutcome;
import io.github.adithyaneurallab.tbi.core.model.ClientType;
import io.github.adithyaneurallab.tbi.core.model.HttpCallRequest;
import io.github.adithyaneurallab.tbi.core.policy.ExceptionClassifier;
import org.springframework.http.HttpRequest;
import org.springframework.http.client.ClientHttpRequestExecution;
import org.springframework.http.client.ClientHttpRequestInterceptor;
import org.springframework.http.client.ClientHttpResponse;

import java.io.IOException;
import java.util.Objects;

/**
 * {@link ClientHttpRequestInterceptor} for Spring {@code RestClient} and {@code RestTemplate}.
 *
 * <p>Evaluates transaction state immediately before dispatch, emits a START event and a
 * COMPLETION event with monotonic HTTP duration, classifies timeouts/exceptions without logging
 * sensitive messages, and deduplicates nested client instrumentation without suppressing retries.
 */
public class TransactionBoundaryHttpInterceptor implements ClientHttpRequestInterceptor {

    /** Optional request attribute name reserved for route template hints. */
    public static final String ROUTE_TEMPLATE_ATTRIBUTE = "io.github.adithyaneurallab.tbi.routeTemplate";

    private static final ThreadLocal<String> ROUTE_TEMPLATE_HINT = new ThreadLocal<>();

    private final BoundaryInspector inspector;
    private final ClientType clientType;

    /**
     * Scopes a known route template hint to outbound HTTP calls executed within {@code action}.
     * Compatible with Spring Framework 6.1+ (where {@code HttpRequest.getAttributes()} does not exist).
     */
    public static <T> T withRouteTemplate(String routeTemplate, java.util.function.Supplier<T> action) {
        String previous = ROUTE_TEMPLATE_HINT.get();
        if (routeTemplate != null && !routeTemplate.isBlank()) {
            ROUTE_TEMPLATE_HINT.set(routeTemplate);
        } else {
            ROUTE_TEMPLATE_HINT.remove();
        }
        try {
            return action.get();
        } finally {
            if (previous != null) {
                ROUTE_TEMPLATE_HINT.set(previous);
            } else {
                ROUTE_TEMPLATE_HINT.remove();
            }
        }
    }

    public TransactionBoundaryHttpInterceptor(BoundaryInspector inspector, ClientType clientType) {
        this.inspector = Objects.requireNonNull(inspector, "inspector must not be null");
        this.clientType = Objects.requireNonNull(clientType, "clientType must not be null");
    }

    public static TransactionBoundaryHttpInterceptor forRestClient(BoundaryInspector inspector) {
        return new TransactionBoundaryHttpInterceptor(inspector, ClientType.REST_CLIENT);
    }

    public static TransactionBoundaryHttpInterceptor forRestTemplate(BoundaryInspector inspector) {
        return new TransactionBoundaryHttpInterceptor(inspector, ClientType.REST_TEMPLATE);
    }

    @Override
    public ClientHttpResponse intercept(
            HttpRequest request,
            byte[] body,
            ClientHttpRequestExecution execution
    ) throws IOException {
        if (!inspector.deduplicationGuard().enter()) {
            try {
                return execution.execute(request, body);
            } finally {
                inspector.deduplicationGuard().exit();
            }
        }

        InspectionHandle handle = InspectionHandle.NOOP;
        boolean completed = false;
        try {
            String method = request.getMethod() != null ? request.getMethod().name() : "UNKNOWN";
            String rawUri = request.getURI() != null ? request.getURI().toString() : "";
            String routeTemplate = extractRouteTemplate(request);

            // May throw TransactionBoundaryViolationException in strict mode before dispatch
            handle = inspector.beginCall(new HttpCallRequest(clientType, method, rawUri, routeTemplate));

            ClientHttpResponse response = execution.execute(request, body);
            int statusCode = safeStatusCode(response);
            handle.completeSuccess(statusCode);
            completed = true;
            return response;
        } catch (Throwable ex) {
            if (handle.isActive() && !completed) {
                CallOutcome outcome = ExceptionClassifier.classify(ex);
                handle.completeFailure(outcome, ex);
                completed = true;
            }
            if (ex instanceof IOException io) {
                throw io;
            }
            if (ex instanceof RuntimeException re) {
                throw re;
            }
            if (ex instanceof Error err) {
                throw err;
            }
            throw new IOException("Outbound HTTP request failed", ex);
        } finally {
            if (handle.isActive() && !completed) {
                handle.complete(CallOutcome.UNKNOWN, null, null);
            }
            inspector.deduplicationGuard().exit();
        }
    }

    private static String extractRouteTemplate(HttpRequest request) {
        String hint = ROUTE_TEMPLATE_HINT.get();
        if (hint != null && !hint.isBlank()) {
            return hint;
        }
        return null;
    }

    private static int safeStatusCode(ClientHttpResponse response) {
        try {
            return response.getStatusCode().value();
        } catch (Throwable ex) {
            return 0;
        }
    }
}
