package io.github.adithyaneurallab.tbi.core.model;

/**
 * Outcome category of an outbound HTTP call.
 */
public enum CallOutcome {
    /** Completed with a 1xx-3xx response status. */
    SUCCESS,
    /** Completed with a 4xx or 5xx HTTP response status. */
    HTTP_ERROR,
    /** Failed due to a connect, read, or request timeout. */
    TIMEOUT,
    /** Reactive or async call cancelled before completion. */
    CANCELLED,
    /** Rejected prior to dispatch by strict mode policy. */
    BLOCKED,
    /** Failed with another exception (only exception type name is logged, never raw message). */
    EXCEPTION,
    /** Still in flight (used for START events) or outcome could not be determined. */
    UNKNOWN
}
