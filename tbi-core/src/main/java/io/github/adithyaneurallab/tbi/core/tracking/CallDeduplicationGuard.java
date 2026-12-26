package io.github.adithyaneurallab.tbi.core.tracking;

import java.util.concurrent.atomic.AtomicInteger;

/**
 * Deduplicates nested HTTP client instrumentation on the same execution stack
 * (e.g., {@code RestClient} delegating to {@code RestTemplate} or layered interceptors)
 * without suppressing distinct retry attempts that execute sequentially.
 */
public final class CallDeduplicationGuard {

    private final ThreadLocal<AtomicInteger> depth = ThreadLocal.withInitial(() -> new AtomicInteger(0));

    /**
     * Attempts to enter an instrumentation scope.
     *
     * @return {@code true} if this is the outermost call and should be inspected;
     *         {@code false} if nested inside an already-active call on the same thread.
     */
    public boolean enter() {
        int current = depth.get().incrementAndGet();
        return current == 1;
    }

    /**
     * Exits the current instrumentation scope. Must be called in a {@code finally} block
     * matching every {@link #enter()} invocation.
     */
    public void exit() {
        AtomicInteger counter = depth.get();
        int remaining = counter.decrementAndGet();
        if (remaining <= 0) {
            depth.remove();
        }
    }
}
