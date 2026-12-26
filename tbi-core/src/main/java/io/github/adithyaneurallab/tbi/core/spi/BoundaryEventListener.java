package io.github.adithyaneurallab.tbi.core.spi;

import io.github.adithyaneurallab.tbi.core.model.BoundaryEvent;

/**
 * Pluggable listener invoked when a {@link BoundaryEvent} is emitted.
 *
 * <p>Implementations should be non-blocking and fast. Any exception thrown by a listener is
 * caught and suppressed so reporting failures never alter application behavior.
 */
@FunctionalInterface
public interface BoundaryEventListener {
    void onEvent(BoundaryEvent event);
}
