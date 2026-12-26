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

    /** Optional request attribute allowing callers to supply a known route template. */
    public static final String ROUTE_TEMPLATE_ATTRIBUTE = "io.github.adithyaneurallab.tbi.routeTemplate";

    private final BoundaryInspector inspector;
    private final ClientType clientType;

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
        Object attr = request.getAttributes().get(ROUTE_TEMPLATE_ATTRIBUTE);
        if (attr instanceof String s && !s.isBlank()) {
            return s;
        }
        // Spring's RestClient / RestTemplate URI template attribute when available
        Object springTemplate = request.getAttributes().get("org.springframework.web.client.RestClient.uriTemplate");
        if (springTemplate instanceof String s && !s.isBlank()) {
            return s;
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
