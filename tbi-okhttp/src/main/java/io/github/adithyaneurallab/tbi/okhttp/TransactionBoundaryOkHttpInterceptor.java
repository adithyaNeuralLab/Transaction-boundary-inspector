package io.github.adithyaneurallab.tbi.okhttp;

import io.github.adithyaneurallab.tbi.core.BoundaryInspector;
import io.github.adithyaneurallab.tbi.core.BoundaryInspector.InspectionHandle;
import io.github.adithyaneurallab.tbi.core.model.ClientType;
import io.github.adithyaneurallab.tbi.core.model.HttpCallRequest;
import io.github.adithyaneurallab.tbi.core.policy.ExceptionClassifier;
import okhttp3.Interceptor;
import okhttp3.Request;
import okhttp3.Response;

import java.io.IOException;
import java.util.Objects;

/**
 * Optional OkHttp {@link Interceptor} evaluating transaction state immediately before dispatch.
 */
public final class TransactionBoundaryOkHttpInterceptor implements Interceptor {

    private final BoundaryInspector inspector;

    public TransactionBoundaryOkHttpInterceptor(BoundaryInspector inspector) {
        this.inspector = Objects.requireNonNull(inspector, "BoundaryInspector must not be null");
    }

    @Override
    public Response intercept(Chain chain) throws IOException {
        if (!inspector.deduplicationGuard().enter()) {
            try {
                return chain.proceed(chain.request());
            } finally {
                inspector.deduplicationGuard().exit();
            }
        }
        InspectionHandle handle = InspectionHandle.NOOP;
        boolean completed = false;
        try {
            Request request = chain.request();
            handle = inspector.beginCall(new HttpCallRequest(
                    ClientType.OKHTTP,
                    request.method(),
                    request.url().toString(),
                    null
            ));
            Response response = chain.proceed(request);
            handle.completeSuccess(response.code());
            completed = true;
            return response;
        } catch (Throwable ex) {
            if (handle.isActive() && !completed) {
                handle.completeFailure(ExceptionClassifier.classify(ex), ex);
                completed = true;
            }
            if (ex instanceof IOException io) throw io;
            if (ex instanceof RuntimeException re) throw re;
            throw new IOException("OkHttp request failed", ex);
        } finally {
            inspector.deduplicationGuard().exit();
        }
    }
}
