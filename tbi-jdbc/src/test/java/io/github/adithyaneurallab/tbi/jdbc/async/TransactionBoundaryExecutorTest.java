package io.github.adithyaneurallab.tbi.jdbc.async;

import io.github.adithyaneurallab.tbi.core.model.EvidenceLevel;
import io.github.adithyaneurallab.tbi.core.timeline.TransactionTimelineEngine;
import io.github.adithyaneurallab.tbi.jdbc.SpringTransactionContextProvider;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

class TransactionBoundaryExecutorTest {

    @Test
    void distinguishesInheritedCorrelationFromIndependentWorkerExecution() throws Exception {
        TransactionTimelineEngine engine = new TransactionTimelineEngine();
        SpringTransactionContextProvider txProvider = new SpringTransactionContextProvider(engine, null);
        DriverManagerDataSource ds = new DriverManagerDataSource("jdbc:h2:mem:tbi-async-test;DB_CLOSE_DELAY=-1", "sa", "");
        TransactionTemplate tx = new TransactionTemplate(new DataSourceTransactionManager(ds));

        var rawPool = Executors.newSingleThreadExecutor();
        TransactionBoundaryExecutor inheritedExec = new TransactionBoundaryExecutor(rawPool, txProvider, engine, true);
        TransactionBoundaryExecutor independentExec = new TransactionBoundaryExecutor(rawPool, txProvider, engine, false);

        AtomicReference<EvidenceLevel> inheritedEv = new AtomicReference<>();
        AtomicReference<EvidenceLevel> independentEv = new AtomicReference<>();
        AtomicReference<String> inheritedCorr = new AtomicReference<>();
        AtomicReference<String> parentCorr = new AtomicReference<>();

        try {
            tx.executeWithoutResult(status -> {
                parentCorr.set(txProvider.currentCorrelationIdIfActive());
                try {
                    inheritedExec.supplyAsync(() -> {
                        inheritedEv.set(TransactionBoundaryExecutor.currentAsyncEvidenceLevel());
                        inheritedCorr.set(TransactionBoundaryExecutor.currentInheritedCorrelationId());
                        return true;
                    }, "inherited-task").get(5, TimeUnit.SECONDS);

                    independentExec.supplyAsync(() -> {
                        independentEv.set(TransactionBoundaryExecutor.currentAsyncEvidenceLevel());
                        return true;
                    }, "independent-task").get(5, TimeUnit.SECONDS);
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            });
        } finally {
            rawPool.shutdownNow();
        }

        assertThat(inheritedEv.get()).isEqualTo(EvidenceLevel.ASYNC_INHERITED);
        assertThat(inheritedCorr.get()).isEqualTo(parentCorr.get());
        assertThat(independentEv.get()).isEqualTo(EvidenceLevel.ASYNC_INDEPENDENT);
        assertThat(engine.getRecentCompleted()).isNotEmpty();
        assertThat(engine.getRecentCompleted().get(0).asyncTaskCount()).isEqualTo(2);
    }
}
