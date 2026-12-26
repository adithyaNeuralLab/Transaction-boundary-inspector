package io.github.adithyaneurallab.tbi.actuator;

import io.github.adithyaneurallab.tbi.core.timeline.TransactionTimeline;
import io.github.adithyaneurallab.tbi.core.timeline.TransactionTimelineEngine;
import org.springframework.boot.actuate.endpoint.annotation.Endpoint;
import org.springframework.boot.actuate.endpoint.annotation.ReadOperation;
import org.springframework.boot.actuate.endpoint.annotation.Selector;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Spring Boot Actuator endpoint exposing recent completed transaction timelines, active
 * transactions, and suspected long-lived transaction leaks at {@code /actuator/tbi-timelines}.
 */
@Endpoint(id = "tbi-timelines")
public class TransactionTimelinesEndpoint {

    private final TransactionTimelineEngine timelineEngine;

    public TransactionTimelinesEndpoint(TransactionTimelineEngine timelineEngine) {
        this.timelineEngine = timelineEngine;
    }

    @ReadOperation
    public Map<String, Object> summary() {
        List<TransactionTimeline> active = timelineEngine.getActiveTimelines();
        List<TransactionTimeline> leaks = timelineEngine.getSuspectedLeaks();
        List<TransactionTimeline> recent = timelineEngine.getRecentCompleted();

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("activeCount", active.size());
        payload.put("suspectedLeakCount", leaks.size());
        payload.put("recentCompletedCount", recent.size());
        payload.put("active", active);
        payload.put("suspectedLeaks", leaks);
        payload.put("recentCompleted", recent);
        return payload;
    }

    @ReadOperation
    public TransactionTimeline byCorrelationId(@Selector String correlationId) {
        return timelineEngine.findByCorrelationId(correlationId).orElse(null);
    }
}
