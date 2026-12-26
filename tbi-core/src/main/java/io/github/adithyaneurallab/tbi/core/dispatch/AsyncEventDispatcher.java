package io.github.adithyaneurallab.tbi.core.dispatch;

import io.github.adithyaneurallab.tbi.core.model.BoundaryEvent;
import io.github.adithyaneurallab.tbi.core.spi.BoundaryEventListener;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Bounded, non-blocking asynchronous event dispatcher protecting application threads from
 * slow listeners or logging stalls. Drops events under extreme backpressure and tracks the drop count.
 */
public final class AsyncEventDispatcher implements BoundaryEventListener, AutoCloseable {

    private static final Logger log = LoggerFactory.getLogger(AsyncEventDispatcher.class);

    private final BlockingQueue<BoundaryEvent> queue;
    private final List<BoundaryEventListener> delegates;
    private final AtomicBoolean running = new AtomicBoolean(true);
    private final AtomicLong droppedCount = new AtomicLong(0);
    private final Thread worker;

    public AsyncEventDispatcher(int queueCapacity, List<BoundaryEventListener> delegates) {
        this.queue = new ArrayBlockingQueue<>(Math.max(16, queueCapacity));
        this.delegates = delegates != null ? List.copyOf(delegates) : List.of();
        this.worker = new Thread(this::drainLoop, "tbi-event-dispatcher");
        this.worker.setDaemon(true);
        this.worker.start();
    }

    @Override
    public void onEvent(BoundaryEvent event) {
        if (!running.get() || event == null) {
            return;
        }
        if (!queue.offer(event)) {
            droppedCount.incrementAndGet();
        }
    }

    public long droppedEvents() {
        return droppedCount.get();
    }

    public int queuedEvents() {
        return queue.size();
    }

    private void drainLoop() {
        while (running.get() || !queue.isEmpty()) {
            try {
                BoundaryEvent event = queue.poll(100, java.util.concurrent.TimeUnit.MILLISECONDS);
                if (event == null) {
                    continue;
                }
                for (BoundaryEventListener delegate : delegates) {
                    try {
                        delegate.onEvent(event);
                    } catch (Throwable ex) {
                        log.debug("Async listener failed (suppressed): {}", ex.getClass().getName());
                    }
                }
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
                break;
            }
        }
    }

    @Override
    public void close() {
        running.set(false);
        worker.interrupt();
    }
}
