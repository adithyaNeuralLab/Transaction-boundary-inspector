package io.github.adithyaneurallab.tbi.jdbc;

import io.github.adithyaneurallab.tbi.core.BoundaryInspector;
import io.github.adithyaneurallab.tbi.core.config.InspectorConfig;
import io.github.adithyaneurallab.tbi.core.model.BoundaryEvent;
import io.github.adithyaneurallab.tbi.core.model.ClientType;
import io.github.adithyaneurallab.tbi.core.model.EventPhase;
import io.github.adithyaneurallab.tbi.core.model.EvidenceLevel;
import io.github.adithyaneurallab.tbi.core.model.HttpCallRequest;
import io.github.adithyaneurallab.tbi.core.tracking.ConnectionHoldTracker;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.assertj.core.api.Assertions.assertThat;

class JdbcTransactionIntegrationTest {

    @Test
    void distinguishesLazyActiveTransactionFromHeldConnectionAndRequiresNew() {
        DriverManagerDataSource rawPrimary = new DriverManagerDataSource(
                "jdbc:h2:mem:tbi-jdbc-test;DB_CLOSE_DELAY=-1", "sa", ""
        );
        ConnectionHoldTracker tracker = new ConnectionHoldTracker();
        SpringTransactionContextProvider txProvider = new SpringTransactionContextProvider();
        InspectingDataSource primaryDs = new InspectingDataSource(rawPrimary, "primary", tracker, txProvider);

        List<BoundaryEvent> events = new CopyOnWriteArrayList<>();
        BoundaryInspector inspector = new BoundaryInspector(
                InspectorConfig.builder().emitInactiveCalls(true).build(),
                txProvider,
                null,
                null,
                tracker,
                List.of(events::add)
        );

        JdbcTemplate jdbc = new JdbcTemplate(primaryDs);
        jdbc.execute("CREATE TABLE IF NOT EXISTS items (id INT PRIMARY KEY)");

        DataSourceTransactionManager txManager = new DataSourceTransactionManager(primaryDs);
        TransactionTemplate requiredTx = new TransactionTemplate(txManager);
        TransactionTemplate requiresNewTx = new TransactionTemplate(txManager);
        requiresNewTx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);

        // 1. Outside transaction -> INACTIVE
        inspector.beginCall(new HttpCallRequest(ClientType.REST_CLIENT, "GET", "https://example.com/a", "/a"))
                .completeSuccess(200);

        // 2. Inside transaction -> CONNECTION_HELD (DataSourceTransactionManager checks out connection on begin)
        requiredTx.executeWithoutResult(status -> {
            String outerCorrId = txProvider.currentCorrelationIdIfActive();
            jdbc.queryForObject("SELECT COUNT(*) FROM items", Integer.class);
            inspector.beginCall(new HttpCallRequest(ClientType.REST_CLIENT, "GET", "https://example.com/b", "/b"))
                    .completeSuccess(200);

            // 3. Suspended outer tx + REQUIRES_NEW inner tx gets distinct correlation ID
            requiresNewTx.executeWithoutResult(innerStatus -> {
                String innerCorrId = txProvider.currentCorrelationIdIfActive();
                assertThat(innerCorrId).isNotEqualTo(outerCorrId);
                jdbc.queryForObject("SELECT COUNT(*) FROM items", Integer.class);
                inspector.beginCall(new HttpCallRequest(ClientType.REST_CLIENT, "GET", "https://example.com/c", "/c"))
                        .completeSuccess(200);
            });
        });

        List<BoundaryEvent> starts = events.stream().filter(e -> e.phase() == EventPhase.START).toList();
        assertThat(starts).hasSize(3);
        assertThat(starts.get(0).evidenceLevel()).isEqualTo(EvidenceLevel.INACTIVE);
        assertThat(starts.get(1).evidenceLevel()).isEqualTo(EvidenceLevel.CONNECTION_HELD);
        assertThat(starts.get(1).dataSourceAlias()).isEqualTo("primary");
        assertThat(starts.get(2).evidenceLevel()).isEqualTo(EvidenceLevel.CONNECTION_HELD);
        assertThat(starts.get(2).transaction().correlationId())
                .isNotEqualTo(starts.get(1).transaction().correlationId());
        assertThat(tracker.activeLeases()).isEmpty();
    }
}
