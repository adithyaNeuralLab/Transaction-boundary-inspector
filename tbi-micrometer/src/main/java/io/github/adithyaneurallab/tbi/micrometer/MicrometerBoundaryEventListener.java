package io.github.adithyaneurallab.tbi.micrometer;

import io.github.adithyaneurallab.tbi.core.model.BoundaryEvent;
import io.github.adithyaneurallab.tbi.core.model.EventPhase;
import io.github.adithyaneurallab.tbi.core.spi.BoundaryEventListener;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Tags;
import io.micrometer.core.instrument.Timer;

import java.util.Objects;
import java.util.concurrent.TimeUnit;

/**
 * Optional Micrometer listener recording counters and timers with strictly bounded,
 * low-cardinality tags (never raw URLs, hosts, IDs, or exception messages).
 */
public class MicrometerBoundaryEventListener implements BoundaryEventListener {

    public static final String CALLS_COUNTER_NAME = "tbi.http.calls";
    public static final String CALL_DURATION_TIMER_NAME = "tbi.http.call.duration";
    public static final String OVERLAP_TIMER_NAME = "tbi.connection.hold.overlap";

    private final MeterRegistry registry;

    public MicrometerBoundaryEventListener(MeterRegistry registry) {
        this.registry = Objects.requireNonNull(registry, "MeterRegistry must not be null");
    }

    @Override
    public void onEvent(BoundaryEvent event) {
        if (event.phase() == EventPhase.START) {
            Tags startTags = Tags.of(
                    "client", event.clientType().name(),
                    "evidence", event.evidenceLevel().name(),
                    "severity", event.severity().name(),
                    "method", safeMethod(event.httpMethod()),
                    "blocked", String.valueOf(event.strictModeBlocked())
            );
            Counter.builder(CALLS_COUNTER_NAME)
                    .description("Outbound HTTP calls inspected by Transaction Boundary Inspector")
                    .tags(startTags)
                    .register(registry)
                    .increment();
            return;
        }

        // COMPLETION event timers
        Tags completionTags = Tags.of(
                "client", event.clientType().name(),
                "evidence", event.evidenceLevel().name(),
                "severity", event.severity().name(),
                "outcome", event.outcome().name(),
                "method", safeMethod(event.httpMethod())
        );

        if (event.httpDurationNanos() != null) {
            Timer.builder(CALL_DURATION_TIMER_NAME)
                    .description("Duration of inspected outbound HTTP calls")
                    .tags(completionTags)
                    .register(registry)
                    .record(event.httpDurationNanos(), TimeUnit.NANOSECONDS);
        }

        if (event.connectionHold() != null && event.connectionHold().overlapNanos() != null) {
            Timer.builder(OVERLAP_TIMER_NAME)
                    .description("Observed overlap between JDBC connection hold and outbound HTTP call")
                    .tags(
                            "client", event.clientType().name(),
                            "outcome", event.outcome().name(),
                            "ds_alias", safeAlias(event.dataSourceAlias())
                    )
                    .register(registry)
                    .record(event.connectionHold().overlapNanos(), TimeUnit.NANOSECONDS);
        }
    }

    private static String safeMethod(String method) {
        if (method == null) {
            return "UNKNOWN";
        }
        return switch (method.toUpperCase()) {
            case "GET", "POST", "PUT", "PATCH", "DELETE", "HEAD", "OPTIONS" -> method.toUpperCase();
            default -> "OTHER";
        };
    }

    private static String safeAlias(String alias) {
        return (alias == null || alias.isBlank()) ? "default" : alias;
    }
}
