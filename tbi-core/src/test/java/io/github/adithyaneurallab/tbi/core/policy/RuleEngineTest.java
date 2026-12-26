package io.github.adithyaneurallab.tbi.core.policy;

import io.github.adithyaneurallab.tbi.core.model.ClientType;
import io.github.adithyaneurallab.tbi.core.model.EvidenceLevel;
import io.github.adithyaneurallab.tbi.core.model.Severity;
import io.github.adithyaneurallab.tbi.core.model.TransactionSnapshot;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class RuleEngineTest {

    @Test
    void matchesHighestSeverityRuleAndRespectsPackageExclusions() {
        BoundaryRule criticalRule = new BoundaryRule(
                "critical-payment-post",
                Set.of(TransactionSnapshot.TxState.ACTIVE),
                Set.of(EvidenceLevel.CONNECTION_HELD),
                Set.of(ClientType.OPEN_FEIGN, ClientType.REST_CLIENT),
                List.of("payments"),
                Set.of("POST"),
                null,
                Duration.ofMillis(10),
                List.of("com.example.safe"),
                Severity.CRITICAL,
                true
        );

        RuleEngine engine = new RuleEngine(List.of(criticalRule));

        var matched = engine.evaluate(new BoundaryRule.RuleContext(
                TransactionSnapshot.TxState.ACTIVE,
                EvidenceLevel.CONNECTION_HELD,
                ClientType.OPEN_FEIGN,
                "payments.internal",
                "/v1/charge",
                "POST",
                null,
                25_000_000L,
                "com.example.orders.CheckoutService"
        ));
        assertThat(matched).isPresent();
        assertThat(matched.get().severity()).isEqualTo(Severity.CRITICAL);
        assertThat(matched.get().blockInStrictMode()).isTrue();

        var excluded = engine.evaluate(new BoundaryRule.RuleContext(
                TransactionSnapshot.TxState.ACTIVE,
                EvidenceLevel.CONNECTION_HELD,
                ClientType.OPEN_FEIGN,
                "payments.internal",
                "/v1/charge",
                "POST",
                null,
                25_000_000L,
                "com.example.safe.AllowedClient"
        ));
        assertThat(excluded).isEmpty();
    }
}
