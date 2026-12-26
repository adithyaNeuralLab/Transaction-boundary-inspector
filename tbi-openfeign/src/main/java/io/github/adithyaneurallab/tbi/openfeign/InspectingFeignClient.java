package io.github.adithyaneurallab.tbi.openfeign;

import feign.Client;
import feign.Request;
import feign.Response;
import io.github.adithyaneurallab.tbi.core.BoundaryInspector;
import io.github.adithyaneurallab.tbi.core.BoundaryInspector.InspectionHandle;
import io.github.adithyaneurallab.tbi.core.model.ClientType;
import io.github.adithyaneurallab.tbi.core.model.HttpCallRequest;
import io.github.adithyaneurallab.tbi.core.policy.ExceptionClassifier;

import java.io.IOException;
import java.util.Objects;

/**
 * Optional OpenFeign {@link Client} decorator evaluating transaction state immediately before
 * remote dispatch while preserving Feign request templates when available.
 */
public final class InspectingFeignClient implements Client {

    private final Client delegate;
    private final BoundaryInspector inspector;

    public InspectingFeignClient(Client delegate, BoundaryInspector inspector) {
        this.delegate = Objects.requireNonNull(delegate, "delegate Feign Client must not be null");
        this.inspector = Objects.requireNonNull(inspector, "BoundaryInspector must not be null");
    }

    @Override
    public Response execute(Request request, Request.Options options) throws IOException {
        if (!inspector.deduplicationGuard().enter()) {
            try {
                return delegate.execute(request, options);
            } finally {
                inspector.deduplicationGuard().exit();
            }
        }
        InspectionHandle handle = InspectionHandle.NOOP;
        boolean completed = false;
        try {
            String template = request.requestTemplate() != null ? request.requestTemplate().path() : null;
            handle = inspector.beginCall(new HttpCallRequest(
                    ClientType.OPEN_FEIGN,
                    request.httpMethod().name(),
                    request.url(),
                    template
            ));
            Response response = delegate.execute(request, options);
            handle.completeSuccess(response.status());
            completed = true;
            return response;
        } catch (Throwable ex) {
            if (handle.isActive() && !completed) {
                handle.completeFailure(ExceptionClassifier.classify(ex), ex);
                completed = true;
            }
            if (ex instanceof IOException io) throw io;
            if (ex instanceof RuntimeException re) throw re;
            throw new IOException("OpenFeign request failed", ex);
        } finally {
            inspector.deduplicationGuard().exit();
        }
    }
}
