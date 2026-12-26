package io.github.adithyaneurallab.tbi.core.model;

/**
 * Snapshot of a tracked JDBC connection hold associated with an outbound HTTP call.
 * All durations are measured using monotonic {@link System#nanoTime()} timestamps.
 *
 * @param dataSourceAlias          logical alias of the wrapped DataSource
 * @param connectionId             inspector-assigned logical handle ID (never credentials or JDBC URL)
 * @param elapsedHoldNanosAtDispatch elapsed time between connection checkout and HTTP dispatch (nullable)
 * @param finalHoldNanosAfterRelease total time between connection checkout and logical close (nullable; set only when closed)
 * @param overlapNanos             directly measurable overlap between connection hold and HTTP call window (nullable)
 * @param stillHeldAtCompletion    true if the connection had not yet been logically closed when the HTTP call completed
 */
public record ConnectionHoldSnapshot(
        String dataSourceAlias,
        String connectionId,
        Long elapsedHoldNanosAtDispatch,
        Long finalHoldNanosAfterRelease,
        Long overlapNanos,
        boolean stillHeldAtCompletion
) {
}
