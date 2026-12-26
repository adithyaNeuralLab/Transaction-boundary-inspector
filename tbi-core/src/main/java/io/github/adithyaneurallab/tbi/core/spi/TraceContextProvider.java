package io.github.adithyaneurallab.tbi.core.spi;

import io.github.adithyaneurallab.tbi.core.model.TraceContext;

/**
 * Optional SPI for extracting distributed trace and span identifiers.
 */
@FunctionalInterface
public interface TraceContextProvider {
    TraceContext currentTrace();

    static TraceContextProvider empty() {
        return TraceContext::empty;
    }
}
