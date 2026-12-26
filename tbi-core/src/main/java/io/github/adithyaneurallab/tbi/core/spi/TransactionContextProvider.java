package io.github.adithyaneurallab.tbi.core.spi;

import io.github.adithyaneurallab.tbi.core.model.TransactionSnapshot;

/**
 * Framework-independent SPI for evaluating the current imperative transaction state.
 */
@FunctionalInterface
public interface TransactionContextProvider {
    TransactionSnapshot currentTransaction();

    static TransactionContextProvider inactive() {
        return TransactionSnapshot::inactive;
    }
}
