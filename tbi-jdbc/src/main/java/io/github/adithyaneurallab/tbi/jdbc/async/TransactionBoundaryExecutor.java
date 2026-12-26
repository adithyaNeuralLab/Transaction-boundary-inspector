package io.github.adithyaneurallab.tbi.jdbc.async;

import io.github.adithyaneurallab.tbi.core.model.EvidenceLevel;
import io.github.adithyaneurallab.tbi.core.timeline.TransactionTimelineEngine;
import io.github.adithyaneurallab.tbi.jdbc.SpringTransactionContextProvider;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Supplier;

/**
 * Asynchronous boundary detection wrapper for {@link ExecutorService}, {@link Executor},
 * Spring {@code @Async} task decorators, scheduled tasks, and {@link CompletableFuture}.
 *
 * <p><strong>Key Guarantee:</strong> Never assumes that a thread-local Spring transaction
 * automatically propagates to another thread. Distinguishes explicitly inherited correlation ID
 * ({@link EvidenceLevel#ASYNC_INHERITED}) from independent worker execution
 * ({@link EvidenceLevel#ASYNC_INDEPENDENT}).
 */
public final class TransactionBoundaryExecutor implements ExecutorService {

    private static final ThreadLocal<String> INHERITED_TX_CORRELATION = new ThreadLocal<>();

    private final ExecutorService delegate;
    private final SpringTransactionContextProvider txProvider;
    private final TransactionTimelineEngine timelineEngine;
    private final boolean propagateCorrelationId;

    public TransactionBoundaryExecutor(
            ExecutorService delegate,
            SpringTransactionContextProvider txProvider,
            TransactionTimelineEngine timelineEngine,
            boolean propagateCorrelationId
    ) {
        this.delegate = Objects.requireNonNull(delegate, "delegate must not be null");
        this.txProvider = txProvider != null ? txProvider : new SpringTransactionContextProvider();
        this.timelineEngine = timelineEngine;
        this.propagateCorrelationId = propagateCorrelationId;
    }

    /** Returns the explicitly inherited parent transaction correlation ID on the current worker thread, if any. */
    public static String currentInheritedCorrelationId() {
        return INHERITED_TX_CORRELATION.get();
    }

    /**
     * Classifies the current thread's async transaction evidence level.
     */
    public static EvidenceLevel currentAsyncEvidenceLevel() {
        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            return EvidenceLevel.TRANSACTION_ACTIVE;
        }
        if (INHERITED_TX_CORRELATION.get() != null) {
            return EvidenceLevel.ASYNC_INHERITED;
        }
        return EvidenceLevel.ASYNC_INDEPENDENT;
    }

    /** Wraps a {@link Runnable} to record async submission and clearly mark thread-boundary semantics. */
    public Runnable wrap(Runnable task, String taskLabel) {
        String parentCorrId = txProvider.currentCorrelationIdIfActive();
        if (timelineEngine != null && parentCorrId != null) {
            EvidenceLevel ev = propagateCorrelationId ? EvidenceLevel.ASYNC_INHERITED : EvidenceLevel.ASYNC_INDEPENDENT;
            timelineEngine.onAsyncSubmitted(parentCorrId, taskLabel != null ? taskLabel : "async-runnable", ev);
        }
        return () -> {
            String previous = INHERITED_TX_CORRELATION.get();
            if (propagateCorrelationId && parentCorrId != null) {
                INHERITED_TX_CORRELATION.set(parentCorrId);
            } else {
                INHERITED_TX_CORRELATION.remove();
            }
            try {
                task.run();
            } finally {
                if (previous != null) {
                    INHERITED_TX_CORRELATION.set(previous);
                } else {
                    INHERITED_TX_CORRELATION.remove();
                }
            }
        };
    }

    /** Convenience helper for {@link CompletableFuture#supplyAsync(Supplier, Executor)}. */
    public <T> CompletableFuture<T> supplyAsync(Supplier<T> supplier, String taskLabel) {
        String parentCorrId = txProvider.currentCorrelationIdIfActive();
        if (timelineEngine != null && parentCorrId != null) {
            EvidenceLevel ev = propagateCorrelationId ? EvidenceLevel.ASYNC_INHERITED : EvidenceLevel.ASYNC_INDEPENDENT;
            timelineEngine.onAsyncSubmitted(parentCorrId, taskLabel != null ? taskLabel : "completable-future", ev);
        }
        return CompletableFuture.supplyAsync(() -> {
            String previous = INHERITED_TX_CORRELATION.get();
            if (propagateCorrelationId && parentCorrId != null) {
                INHERITED_TX_CORRELATION.set(parentCorrId);
            } else {
                INHERITED_TX_CORRELATION.remove();
            }
            try {
                return supplier.get();
            } finally {
                if (previous != null) {
                    INHERITED_TX_CORRELATION.set(previous);
                } else {
                    INHERITED_TX_CORRELATION.remove();
                }
            }
        }, delegate);
    }

    private <T> Callable<T> wrapCallable(Callable<T> task) {
        String parentCorrId = txProvider.currentCorrelationIdIfActive();
        if (timelineEngine != null && parentCorrId != null) {
            EvidenceLevel ev = propagateCorrelationId ? EvidenceLevel.ASYNC_INHERITED : EvidenceLevel.ASYNC_INDEPENDENT;
            timelineEngine.onAsyncSubmitted(parentCorrId, "async-callable", ev);
        }
        return () -> {
            String previous = INHERITED_TX_CORRELATION.get();
            if (propagateCorrelationId && parentCorrId != null) {
                INHERITED_TX_CORRELATION.set(parentCorrId);
            } else {
                INHERITED_TX_CORRELATION.remove();
            }
            try {
                return task.call();
            } finally {
                if (previous != null) {
                    INHERITED_TX_CORRELATION.set(previous);
                } else {
                    INHERITED_TX_CORRELATION.remove();
                }
            }
        };
    }

    @Override
    public void execute(Runnable command) { delegate.execute(wrap(command, "executor-runnable")); }
    @Override
    public void shutdown() { delegate.shutdown(); }
    @Override
    public List<Runnable> shutdownNow() { return delegate.shutdownNow(); }
    @Override
    public boolean isShutdown() { return delegate.isShutdown(); }
    @Override
    public boolean isTerminated() { return delegate.isTerminated(); }
    @Override
    public boolean awaitTermination(long timeout, TimeUnit unit) throws InterruptedException { return delegate.awaitTermination(timeout, unit); }
    @Override
    public <T> Future<T> submit(Callable<T> task) { return delegate.submit(wrapCallable(task)); }
    @Override
    public <T> Future<T> submit(Runnable task, T result) { return delegate.submit(wrap(task, "executor-submit"), result); }
    @Override
    public Future<?> submit(Runnable task) { return delegate.submit(wrap(task, "executor-submit")); }
    @Override
    public <T> List<Future<T>> invokeAll(Collection<? extends Callable<T>> tasks) throws InterruptedException {
        return delegate.invokeAll(tasks.stream().map(this::wrapCallable).toList());
    }
    @Override
    public <T> List<Future<T>> invokeAll(Collection<? extends Callable<T>> tasks, long timeout, TimeUnit unit) throws InterruptedException {
        return delegate.invokeAll(tasks.stream().map(this::wrapCallable).toList(), timeout, unit);
    }
    @Override
    public <T> T invokeAny(Collection<? extends Callable<T>> tasks) throws InterruptedException, ExecutionException {
        return delegate.invokeAny(tasks.stream().map(this::wrapCallable).toList());
    }
    @Override
    public <T> T invokeAny(Collection<? extends Callable<T>> tasks, long timeout, TimeUnit unit) throws InterruptedException, ExecutionException, TimeoutException {
        return delegate.invokeAny(tasks.stream().map(this::wrapCallable).toList(), timeout, unit);
    }
}
