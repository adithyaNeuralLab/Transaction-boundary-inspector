package io.github.adithyaneurallab.tbi.httpclient.jdk;

import io.github.adithyaneurallab.tbi.core.BoundaryInspector;
import io.github.adithyaneurallab.tbi.core.BoundaryInspector.InspectionHandle;
import io.github.adithyaneurallab.tbi.core.model.ClientType;
import io.github.adithyaneurallab.tbi.core.model.HttpCallRequest;
import io.github.adithyaneurallab.tbi.core.policy.ExceptionClassifier;

import java.io.IOException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;

/**
 * Optional decorator for Java 11+ {@link HttpClient} capturing transaction boundary evidence
 * for both synchronous ({@link #send}) and asynchronous ({@link #sendAsync}) calls.
 *
 * <p>For async calls, transaction state is evaluated on the <em>submitting</em> thread before
 * dispatch and never assumes thread-local propagation onto HTTP callback threads.
 */
public final class InspectingJdkHttpClient {

    private final HttpClient delegate;
    private final BoundaryInspector inspector;

    public InspectingJdkHttpClient(HttpClient delegate, BoundaryInspector inspector) {
        this.delegate = Objects.requireNonNull(delegate, "delegate HttpClient must not be null");
        this.inspector = Objects.requireNonNull(inspector, "BoundaryInspector must not be null");
    }

    public HttpClient delegate() {
        return delegate;
    }

    public <T> HttpResponse<T> send(HttpRequest request, HttpResponse.BodyHandler<T> bodyHandler)
            throws IOException, InterruptedException {
        return send(request, bodyHandler, null);
    }

    public <T> HttpResponse<T> send(HttpRequest request, HttpResponse.BodyHandler<T> bodyHandler, String routeTemplate)
            throws IOException, InterruptedException {
        if (!inspector.deduplicationGuard().enter()) {
            try {
                return delegate.send(request, bodyHandler);
            } finally {
                inspector.deduplicationGuard().exit();
            }
        }
        InspectionHandle handle = InspectionHandle.NOOP;
        boolean completed = false;
        try {
            handle = inspector.beginCall(new HttpCallRequest(
                    ClientType.JDK_HTTPCLIENT,
                    request.method(),
                    request.uri().toString(),
                    routeTemplate
            ));
            HttpResponse<T> response = delegate.send(request, bodyHandler);
            handle.completeSuccess(response.statusCode());
            completed = true;
            return response;
        } catch (Throwable ex) {
            if (handle.isActive() && !completed) {
                handle.completeFailure(ExceptionClassifier.classify(ex), ex);
                completed = true;
            }
            if (ex instanceof IOException io) throw io;
            if (ex instanceof InterruptedException ie) throw ie;
            if (ex instanceof RuntimeException re) throw re;
            throw new IOException("JDK HttpClient call failed", ex);
        } finally {
            inspector.deduplicationGuard().exit();
        }
    }

    public <T> CompletableFuture<HttpResponse<T>> sendAsync(
            HttpRequest request,
            HttpResponse.BodyHandler<T> bodyHandler,
            String routeTemplate
    ) {
        InspectionHandle handle = inspector.beginCall(new HttpCallRequest(
                ClientType.JDK_HTTPCLIENT,
                request.method(),
                request.uri().toString(),
                routeTemplate
        ));
        return delegate.sendAsync(request, bodyHandler).whenComplete((response, error) -> {
            if (error != null) {
                handle.completeFailure(ExceptionClassifier.classify(error), error);
            } else if (response != null) {
                handle.completeSuccess(response.statusCode());
            }
        });
    }
}
