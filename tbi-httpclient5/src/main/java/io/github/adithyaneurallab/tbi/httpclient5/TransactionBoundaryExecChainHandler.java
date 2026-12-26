package io.github.adithyaneurallab.tbi.httpclient5;

import io.github.adithyaneurallab.tbi.core.BoundaryInspector;
import io.github.adithyaneurallab.tbi.core.BoundaryInspector.InspectionHandle;
import io.github.adithyaneurallab.tbi.core.model.ClientType;
import io.github.adithyaneurallab.tbi.core.model.HttpCallRequest;
import io.github.adithyaneurallab.tbi.core.policy.ExceptionClassifier;
import org.apache.hc.client5.http.classic.ExecChain;
import org.apache.hc.client5.http.classic.ExecChainHandler;
import org.apache.hc.core5.http.ClassicHttpRequest;
import org.apache.hc.core5.http.ClassicHttpResponse;
import org.apache.hc.core5.http.HttpException;

import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.Objects;

/**
 * Optional Apache HttpClient 5 {@link ExecChainHandler} evaluating transaction state immediately
 * before remote dispatch.
 */
public final class TransactionBoundaryExecChainHandler implements ExecChainHandler {

    private final BoundaryInspector inspector;

    public TransactionBoundaryExecChainHandler(BoundaryInspector inspector) {
        this.inspector = Objects.requireNonNull(inspector, "BoundaryInspector must not be null");
    }

    @Override
    public ClassicHttpResponse execute(
            ClassicHttpRequest request,
            ExecChain.Scope scope,
            ExecChain chain
    ) throws IOException, HttpException {
        if (!inspector.deduplicationGuard().enter()) {
            try {
                return chain.proceed(request, scope);
            } finally {
                inspector.deduplicationGuard().exit();
            }
        }
        InspectionHandle handle = InspectionHandle.NOOP;
        boolean completed = false;
        try {
            String rawUri = extractUri(request);
            handle = inspector.beginCall(new HttpCallRequest(
                    ClientType.APACHE_HTTPCLIENT5,
                    request.getMethod(),
                    rawUri,
                    null
            ));
            ClassicHttpResponse response = chain.proceed(request, scope);
            handle.completeSuccess(response.getCode());
            completed = true;
            return response;
        } catch (Throwable ex) {
            if (handle.isActive() && !completed) {
                handle.completeFailure(ExceptionClassifier.classify(ex), ex);
                completed = true;
            }
            if (ex instanceof IOException io) throw io;
            if (ex instanceof HttpException he) throw he;
            if (ex instanceof RuntimeException re) throw re;
            throw new IOException("Apache HttpClient 5 request failed", ex);
        } finally {
            inspector.deduplicationGuard().exit();
        }
    }

    private static String extractUri(ClassicHttpRequest request) {
        try {
            URI uri = request.getUri();
            return uri != null ? uri.toString() : request.getPath();
        } catch (URISyntaxException ex) {
            return request.getPath();
        }
    }
}
