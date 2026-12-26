package io.github.adithyaneurallab.tbi.core.timeline;

import io.github.adithyaneurallab.tbi.core.model.CallOutcome;
import io.github.adithyaneurallab.tbi.core.model.EvidenceLevel;
import io.github.adithyaneurallab.tbi.core.model.Severity;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

class TransactionTimelineEngineTest {

    @Test
    void reconstructsLifecycleAndDetectsNPlusOneCalls() {
        TransactionTimelineEngine engine = new TransactionTimelineEngine(
                16, 64, Duration.ofMillis(500), Duration.ofSeconds(2), Duration.ofSeconds(10), 2, 3
        );
        String corrId = "tx-nplusone";
        engine.onTransactionBegin(corrId, "OrderService.bulkSync", false);
        engine.onConnectionAcquired(corrId, "primary", "primary#conn-1", 1_200_000L);
        engine.onSqlExecuted(corrId, "primary", "SELECT * FROM orders WHERE status = ?", 500_000L);

        for (int i = 0; i < 3; i++) {
            engine.onHttpStart(corrId, "GET", "pay.example.com", "/payments/{id}", EvidenceLevel.CONNECTION_HELD, Severity.WARN);
            engine.onHttpComplete(corrId, "GET", "pay.example.com", "/payments/{id}", 5_000_000L,
                    EvidenceLevel.CONNECTION_HELD, CallOutcome.SUCCESS, Severity.WARN);
        }

        engine.onConnectionReleased(corrId, "primary", "primary#conn-1", 20_000_000L);
        TransactionTimeline timeline = engine.onTransactionComplete(corrId, "COMMITTED");

        assertThat(timeline).isNotNull();
        assertThat(timeline.completed()).isTrue();
        assertThat(timeline.httpCallCount()).isEqualTo(3);
        assertThat(timeline.sqlExecutionCount()).isEqualTo(1);
        assertThat(timeline.connectionAcquireCount()).isEqualTo(1);
        assertThat(timeline.highestSeverity()).isEqualTo(Severity.CRITICAL);
        assertThat(timeline.findings()).anyMatch(f -> "N_PLUS_ONE_REMOTE_CALL".equals(f.code()));
        assertThat(engine.activeCount()).isZero();
    }

    @Test
    void detectsSuspectedLongLivedTransactionLeak() throws InterruptedException {
        TransactionTimelineEngine engine = new TransactionTimelineEngine(
                16, 64, Duration.ofMillis(500), Duration.ofSeconds(2), Duration.ofMillis(10), 2, 4
        );
        engine.onTransactionBegin("tx-leak", "Manual.open", false);
        Thread.sleep(25);

        assertThat(engine.getSuspectedLeaks()).hasSize(1);
        assertThat(engine.getSuspectedLeaks().get(0).suspectedLeak()).isTrue();
        assertThat(engine.getSuspectedLeaks().get(0).highestSeverity()).isEqualTo(Severity.CRITICAL);
    }
}
