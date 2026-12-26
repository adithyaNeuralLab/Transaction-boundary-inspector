package io.github.adithyaneurallab.tbi.core.policy;

import io.github.adithyaneurallab.tbi.core.model.CallOutcome;

import java.net.SocketTimeoutException;
import java.net.http.HttpTimeoutException;
import java.util.concurrent.CancellationException;
import java.util.concurrent.TimeoutException;

/**
 * Classifies exceptions into safe {@link CallOutcome} categories without logging sensitive messages.
 */
public final class ExceptionClassifier {

    private ExceptionClassifier() {
    }

    public static CallOutcome classify(Throwable throwable) {
        if (throwable == null) {
            return CallOutcome.UNKNOWN;
        }
        Throwable current = throwable;
        int depth = 0;
        while (current != null && depth < 8) {
            if (current instanceof SocketTimeoutException
                    || current instanceof HttpTimeoutException
                    || current instanceof TimeoutException) {
                return CallOutcome.TIMEOUT;
            }
            if (current instanceof CancellationException) {
                return CallOutcome.CANCELLED;
            }
            String name = current.getClass().getSimpleName();
            if (name.contains("Timeout")) {
                return CallOutcome.TIMEOUT;
            }
            if (name.contains("Cancel")) {
                return CallOutcome.CANCELLED;
            }
            current = current.getCause();
            depth++;
        }
        return CallOutcome.EXCEPTION;
    }

    public static CallOutcome classifyStatus(int statusCode) {
        if (statusCode >= 400) {
            return CallOutcome.HTTP_ERROR;
        }
        return CallOutcome.SUCCESS;
    }
}
