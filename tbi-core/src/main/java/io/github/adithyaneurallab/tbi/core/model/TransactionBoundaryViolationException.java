package io.github.adithyaneurallab.tbi.core.model;

/**
 * Exception thrown before HTTP dispatch <em>only</em> when test-only strict mode is enabled
 * and an outbound call violates the configured transaction boundary policy.
 */
public class TransactionBoundaryViolationException extends RuntimeException {
    private final BoundaryEvent event;

    public TransactionBoundaryViolationException(String message, BoundaryEvent event) {
        super(message);
        this.event = event;
    }

    public BoundaryEvent getEvent() {
        return event;
    }
}
