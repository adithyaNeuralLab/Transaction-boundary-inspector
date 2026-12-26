package io.github.adithyaneurallab.tbi.core.model;

/**
 * Lifecycle phase of an emitted {@link BoundaryEvent}.
 */
public enum EventPhase {
    /** Emitted immediately before outbound HTTP dispatch for real-time detection. */
    START,
    /** Emitted once the HTTP call finishes, times out, is cancelled, or throws an exception. */
    COMPLETION
}
