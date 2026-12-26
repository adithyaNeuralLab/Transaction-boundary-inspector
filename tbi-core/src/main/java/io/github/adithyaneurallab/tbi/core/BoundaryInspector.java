package io.github.adithyaneurallab.tbi.core;

import io.github.adithyaneurallab.tbi.core.alert.AlertEvent;
import io.github.adithyaneurallab.tbi.core.alert.AlertNotifier;
import io.github.adithyaneurallab.tbi.core.anomaly.AnomalyDetector;
import io.github.adithyaneurallab.tbi.core.config.InspectorConfig;
import io.github.adithyaneurallab.tbi.core.model.BoundaryEvent;
import io.github.adithyaneurallab.tbi.core.model.CallOutcome;
import io.github.adithyaneurallab.tbi.core.model.ConnectionHoldSnapshot;
import io.github.adithyaneurallab.tbi.core.model.EventPhase;
import io.github.adithyaneurallab.tbi.core.model.EvidenceLevel;
import io.github.adithyaneurallab.tbi.core.model.HttpCallRequest;
import io.github.adithyaneurallab.tbi.core.model.PoolMetricsSnapshot;
import io.github.adithyaneurallab.tbi.core.model.Severity;
import io.github.adithyaneurallab.tbi.core.model.StackFrameInfo;
import io.github.adithyaneurallab.tbi.core.model.TraceContext;
import io.github.adithyaneurallab.tbi.core.model.TransactionBoundaryViolationException;
import io.github.adithyaneurallab.tbi.core.model.TransactionSnapshot;
import io.github.adithyaneurallab.tbi.core.policy.BoundaryRule;
import io.github.adithyaneurallab.tbi.core.policy.RecommendationEngine;
import io.github.adithyaneurallab.tbi.core.policy.RuleEngine;
import io.github.adithyaneurallab.tbi.core.policy.SeverityEvaluator;
import io.github.adithyaneurallab.tbi.core.sanitize.RedactionPolicy;
import io.github.adithyaneurallab.tbi.core.sanitize.StackTraceCapture;
import io.github.adithyaneurallab.tbi.core.sanitize.UrlSanitizer;
import io.github.adithyaneurallab.tbi.core.spi.BoundaryEventListener;
import io.github.adithyaneurallab.tbi.core.spi.PoolMetricsProvider;
import io.github.adithyaneurallab.tbi.core.spi.TraceContextProvider;
import io.github.adithyaneurallab.tbi.core.spi.TransactionContextProvider;
import io.github.adithyaneurallab.tbi.core.timeline.TransactionTimelineEngine;
import io.github.adithyaneurallab.tbi.core.tracking.CallDeduplicationGuard;
import io.github.adithyaneurallab.tbi.core.tracking.ConnectionHoldTracker;
import io.github.adithyaneurallab.tbi.core.tracking.ConnectionHoldTracker.ConnectionLease;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Core orchestrator for Transaction Boundary Inspector.
 *
 * <p>Evaluates transaction and connection-hold evidence immediately before outbound HTTP dispatch,
 * emits a {@link EventPhase#START} event and a {@link EventPhase#COMPLETION} event, applies
 * sanitization and sampling, deduplicates nested client instrumentation, and guarantees that
 * reporting failures never alter application behavior (except intentional strict-mode rejection).
 */
public final class BoundaryInspector {

    private static final Logger log = LoggerFactory.getLogger(BoundaryInspector.class);

    private final InspectorConfig config;
    private final TransactionContextProvider transactionProvider;
    private final TraceContextProvider traceProvider;
    private final PoolMetricsProvider poolMetricsProvider;
    private final ConnectionHoldTracker connectionHoldTracker;
    private final CallDeduplicationGuard deduplicationGuard;
    private final List<BoundaryEventListener> listeners;
    private final TransactionTimelineEngine timelineEngine;
    private final AnomalyDetector anomalyDetector;
    private final RuleEngine ruleEngine;
    private final List<AlertNotifier> alertNotifiers;
    private final RedactionPolicy redactionPolicy;

    /** Backward-compatible v1.0.0 constructor. */
    public BoundaryInspector(
            InspectorConfig config,
            TransactionContextProvider transactionProvider,
            TraceContextProvider traceProvider,
            PoolMetricsProvider poolMetricsProvider,
            ConnectionHoldTracker connectionHoldTracker,
            List<BoundaryEventListener> listeners
    ) {
        this(config, transactionProvider, traceProvider, poolMetricsProvider, connectionHoldTracker,
                listeners, new TransactionTimelineEngine(), new AnomalyDetector(), new RuleEngine(),
                List.of(), RedactionPolicy.defaults());
    }

    public BoundaryInspector(
            InspectorConfig config,
            TransactionContextProvider transactionProvider,
            TraceContextProvider traceProvider,
            PoolMetricsProvider poolMetricsProvider,
            ConnectionHoldTracker connectionHoldTracker,
            List<BoundaryEventListener> listeners,
            TransactionTimelineEngine timelineEngine,
            AnomalyDetector anomalyDetector,
            RuleEngine ruleEngine,
            List<AlertNotifier> alertNotifiers,
            RedactionPolicy redactionPolicy
    ) {
        this.config = config != null ? config : InspectorConfig.defaults();
        this.transactionProvider = transactionProvider != null ? transactionProvider : TransactionContextProvider.inactive();
        this.traceProvider = traceProvider != null ? traceProvider : TraceContextProvider.empty();
        this.poolMetricsProvider = poolMetricsProvider != null ? poolMetricsProvider : PoolMetricsProvider.none();
        this.connectionHoldTracker = connectionHoldTracker != null ? connectionHoldTracker : new ConnectionHoldTracker();
        this.deduplicationGuard = new CallDeduplicationGuard();
        this.listeners = new CopyOnWriteArrayList<>(listeners != null ? listeners : List.of());
        this.timelineEngine = timelineEngine != null ? timelineEngine : new TransactionTimelineEngine();
        this.anomalyDetector = anomalyDetector != null ? anomalyDetector : new AnomalyDetector();
        this.ruleEngine = ruleEngine != null ? ruleEngine : new RuleEngine();
        this.alertNotifiers = new CopyOnWriteArrayList<>(alertNotifiers != null ? alertNotifiers : List.of());
        this.redactionPolicy = redactionPolicy != null ? redactionPolicy : RedactionPolicy.defaults();
    }

    public TransactionTimelineEngine timelineEngine() {
        return timelineEngine;
    }

    public AnomalyDetector anomalyDetector() {
        return anomalyDetector;
    }

    public RuleEngine ruleEngine() {
        return ruleEngine;
    }

    public RedactionPolicy redactionPolicy() {
        return redactionPolicy;
    }

    public void addAlertNotifier(AlertNotifier notifier) {
        if (notifier != null) {
            alertNotifiers.add(notifier);
        }
    }

    public InspectorConfig config() {
        return config;
    }

    public ConnectionHoldTracker connectionHoldTracker() {
        return connectionHoldTracker;
    }

    public CallDeduplicationGuard deduplicationGuard() {
        return deduplicationGuard;
    }

    public void addListener(BoundaryEventListener listener) {
        if (listener != null) {
            listeners.add(listener);
        }
    }

    /**
     * Begins inspecting an outbound HTTP call using the configured imperative transaction provider.
     *
     * @throws TransactionBoundaryViolationException only when strict mode is enabled and violated
     */
    public InspectionHandle beginCall(HttpCallRequest request) {
        return beginCall(request, transactionProvider.currentTransaction(), Thread.currentThread().getId());
    }

    /**
     * Begins inspecting an outbound HTTP call with an explicit transaction snapshot (used by
     * reactive integrations reading Reactor context instead of thread-local state).
     *
     * @throws TransactionBoundaryViolationException only when strict mode is enabled and violated
     */
    public InspectionHandle beginCall(HttpCallRequest request, TransactionSnapshot txSnapshot, long ownerThreadId) {
        if (!config.enabled() || !config.enabledClients().contains(request.clientType())) {
            return InspectionHandle.NOOP;
        }

        UrlSanitizer.SanitizedDestination dest;
        try {
            dest = UrlSanitizer.sanitize(request.rawUri(), request.routeTemplate());
        } catch (RuntimeException ex) {
            dest = new UrlSanitizer.SanitizedDestination("unknown", "/");
        }

        if (isDestinationExcluded(dest.host(), dest.routeTemplate())) {
            return InspectionHandle.NOOP;
        }

        if (!shouldSample()) {
            return InspectionHandle.NOOP;
        }

        TransactionSnapshot tx = txSnapshot != null ? txSnapshot : TransactionSnapshot.inactive();
        long dispatchNanos = connectionHoldTracker.nowNanos();

        Optional<ConnectionLease> activeLease = Optional.empty();
        EvidenceLevel evidence;
        if (tx.isUnknown()) {
            evidence = EvidenceLevel.UNKNOWN;
        } else if (tx.isActive()) {
            activeLease = connectionHoldTracker.findActiveLease(tx.correlationId(), ownerThreadId);
            evidence = activeLease.isPresent() ? EvidenceLevel.CONNECTION_HELD : EvidenceLevel.TRANSACTION_ACTIVE;
        } else {
            evidence = EvidenceLevel.INACTIVE;
        }

        if (evidence == EvidenceLevel.INACTIVE && !config.emitInactiveCalls()) {
            return InspectionHandle.NOOP;
        }

        String callId = UUID.randomUUID().toString();
        TraceContext trace = safeTrace();
        List<StackFrameInfo> stack = safeStack();
        ConnectionHoldSnapshot holdAtDispatch = activeLease
                .map(lease -> connectionHoldTracker.snapshotAtDispatch(lease, dispatchNanos))
                .orElse(null);
        String dsAlias = activeLease.map(ConnectionLease::dataSourceAlias).orElse(null);
        PoolMetricsSnapshot poolMetrics = dsAlias != null ? safePoolMetrics(dsAlias) : null;

        boolean strictBlock = SeverityEvaluator.shouldBlockInStrictMode(evidence, config);
        Severity severity = strictBlock ? Severity.HIGH : SeverityEvaluator.evaluate(evidence, null, config);
        String callerClass = stack.isEmpty() ? null : stack.get(0).className();
        var ruleMatch = ruleEngine.evaluate(new BoundaryRule.RuleContext(
                tx.state(), evidence, request.clientType(), dest.host(), dest.routeTemplate(),
                normalizeMethod(request.method()), null,
                holdAtDispatch != null ? holdAtDispatch.elapsedHoldNanosAtDispatch() : null,
                callerClass
        ));
        if (ruleMatch.isPresent()) {
            if (ruleMatch.get().severity().ordinal() > severity.ordinal()) {
                severity = ruleMatch.get().severity();
            }
            if (config.strictMode() && ruleMatch.get().blockInStrictMode()) {
                strictBlock = true;
            }
        }
        CallOutcome startOutcome = strictBlock ? CallOutcome.BLOCKED : CallOutcome.UNKNOWN;
        String recommendation = RecommendationEngine.recommend(evidence, startOutcome);

        if (tx.correlationId() != null) {
            final Severity startSeverity = severity;
            final UrlSanitizer.SanitizedDestination finalDest = dest;
            final String finalMethod = normalizeMethod(request.method());
            safeRun(() -> timelineEngine.onHttpStart(
                    tx.correlationId(), finalMethod, finalDest.host(), finalDest.routeTemplate(), evidence, startSeverity));
        }

        BoundaryEvent startEvent = new BoundaryEvent(
                UUID.randomUUID().toString(),
                callId,
                EventPhase.START,
                Instant.now(),
                trace,
                normalizeMethod(request.method()),
                dest.host(),
                dest.routeTemplate(),
                request.clientType(),
                tx,
                evidence,
                severity,
                startOutcome,
                null,
                strictBlock ? TransactionBoundaryViolationException.class.getName() : null,
                null,
                dsAlias,
                holdAtDispatch,
                poolMetrics,
                stack,
                recommendation,
                strictBlock
        );

        dispatchEvent(startEvent);

        if (strictBlock) {
            throw new TransactionBoundaryViolationException(
                    "Outbound HTTP call blocked by Transaction Boundary Inspector strict mode: "
                            + normalizeMethod(request.method()) + " " + dest.host() + dest.routeTemplate()
                            + " [evidence=" + evidence + "]",
                    startEvent
            );
        }

        return new ActiveInspectionHandle(
                this,
                callId,
                request,
                dest,
                tx,
                evidence,
                trace,
                stack,
                dsAlias,
                activeLease.orElse(null),
                dispatchNanos
        );
    }

    private void completeCall(
            ActiveInspectionHandle handle,
            CallOutcome outcome,
            Integer statusCode,
            String exceptionType
    ) {
        long completionNanos = connectionHoldTracker.nowNanos();
        long durationNanos = Math.max(0L, completionNanos - handle.dispatchNanos);

        ConnectionHoldSnapshot holdSnapshot = null;
        if (handle.lease != null) {
            holdSnapshot = connectionHoldTracker.snapshotAtCompletion(handle.lease, handle.dispatchNanos, completionNanos);
        }
        PoolMetricsSnapshot poolMetrics = handle.dataSourceAlias != null ? safePoolMetrics(handle.dataSourceAlias) : null;
        Severity severity = SeverityEvaluator.evaluate(handle.evidence, durationNanos, config);
        String callerClass = handle.stack.isEmpty() ? null : handle.stack.get(0).className();
        var ruleMatch = ruleEngine.evaluate(new BoundaryRule.RuleContext(
                handle.tx.state(), handle.evidence, handle.request.clientType(),
                handle.destination.host(), handle.destination.routeTemplate(),
                normalizeMethod(handle.request.method()), null,
                holdSnapshot != null ? holdSnapshot.finalHoldNanosAfterRelease() : null,
                callerClass
        ));
        if (ruleMatch.isPresent() && ruleMatch.get().severity().ordinal() > severity.ordinal()) {
            severity = ruleMatch.get().severity();
        }
        CallOutcome safeOutcome = outcome != null ? outcome : CallOutcome.UNKNOWN;
        String recommendation = RecommendationEngine.recommend(handle.evidence, safeOutcome);

        Severity finalSeverity = severity;
        if (handle.tx.correlationId() != null) {
            safeRun(() -> timelineEngine.onHttpComplete(
                    handle.tx.correlationId(), normalizeMethod(handle.request.method()),
                    handle.destination.host(), handle.destination.routeTemplate(),
                    durationNanos, handle.evidence, safeOutcome, finalSeverity));
        }
        String destKey = normalizeMethod(handle.request.method()) + " " + handle.destination.host() + handle.destination.routeTemplate();
        safeRun(() -> anomalyDetector.observe(AnomalyDetector.MetricKind.HTTP_DURATION, destKey, durationNanos)
                .ifPresent(anomaly -> emitAlert(new AlertEvent(
                        UUID.randomUUID().toString(),
                        "HTTP_DURATION_ANOMALY",
                        Severity.HIGH,
                        Instant.now(),
                        handle.tx.correlationId(),
                        "Outbound HTTP duration anomaly detected",
                        "route=" + destKey + ", observedMs=" + (anomaly.observedNanos() / 1_000_000.0)
                                + ", baselineMeanMs=" + (anomaly.baselineMeanNanos() / 1_000_000.0)
                                + ", zScore=" + anomaly.zScore(),
                        anomaly.note()
                ))));
        if (holdSnapshot != null && holdSnapshot.finalHoldNanosAfterRelease() != null) {
            long holdNanos = holdSnapshot.finalHoldNanosAfterRelease();
            safeRun(() -> anomalyDetector.observe(AnomalyDetector.MetricKind.CONNECTION_HOLD, handle.dataSourceAlias, holdNanos)
                    .ifPresent(anomaly -> emitAlert(new AlertEvent(
                            UUID.randomUUID().toString(),
                            "CONNECTION_HOLD_ANOMALY",
                            Severity.HIGH,
                            Instant.now(),
                            handle.tx.correlationId(),
                            "JDBC connection hold anomaly detected",
                            "dataSource=" + handle.dataSourceAlias + ", observedMs=" + (anomaly.observedNanos() / 1_000_000.0)
                                    + ", zScore=" + anomaly.zScore(),
                            anomaly.note()
                    ))));
        }

        BoundaryEvent completionEvent = new BoundaryEvent(
                UUID.randomUUID().toString(),
                handle.callId,
                EventPhase.COMPLETION,
                Instant.now(),
                handle.trace,
                normalizeMethod(handle.request.method()),
                handle.destination.host(),
                handle.destination.routeTemplate(),
                handle.request.clientType(),
                handle.tx,
                handle.evidence,
                severity,
                safeOutcome,
                statusCode,
                exceptionType,
                durationNanos,
                handle.dataSourceAlias,
                holdSnapshot,
                poolMetrics,
                handle.stack,
                recommendation,
                false
        );

        dispatchEvent(completionEvent);
        if (severity == Severity.CRITICAL || severity == Severity.HIGH) {
            emitAlert(new AlertEvent(
                    UUID.randomUUID().toString(),
                    "BOUNDARY_" + severity.name(),
                    severity,
                    completionEvent.timestamp(),
                    handle.tx.correlationId(),
                    "Outbound HTTP call inside database boundary (" + handle.evidence + ")",
                    normalizeMethod(handle.request.method()) + " " + handle.destination.host() + handle.destination.routeTemplate(),
                    recommendation
            ));
        }
    }

    private void emitAlert(AlertEvent alert) {
        for (AlertNotifier notifier : alertNotifiers) {
            try {
                notifier.notify(alert);
            } catch (Throwable ex) {
                log.debug("AlertNotifier threw {} (suppressed)", ex.getClass().getName());
            }
        }
    }

    private static void safeRun(Runnable action) {
        try {
            action.run();
        } catch (Throwable ex) {
            log.debug("Diagnostic hook threw {} (suppressed)", ex.getClass().getName());
        }
    }

    private void dispatchEvent(BoundaryEvent event) {
        for (BoundaryEventListener listener : listeners) {
            try {
                listener.onEvent(event);
            } catch (Throwable ex) {
                log.debug("BoundaryEventListener threw {} (suppressed to protect application flow)",
                        ex.getClass().getName());
            }
        }
    }

    private boolean isDestinationExcluded(String host, String routeTemplate) {
        List<String> exclusions = config.excludedDestinations();
        if (exclusions.isEmpty()) {
            return false;
        }
        String combined = host + routeTemplate;
        for (String pattern : exclusions) {
            if (pattern == null || pattern.isBlank()) {
                continue;
            }
            String p = pattern.trim().toLowerCase();
            if (host.equalsIgnoreCase(p) || host.toLowerCase().contains(p) || combined.toLowerCase().contains(p)) {
                return true;
            }
        }
        return false;
    }

    private boolean shouldSample() {
        double rate = config.samplingRate();
        if (rate >= 1.0) {
            return true;
        }
        if (rate <= 0.0) {
            return false;
        }
        return ThreadLocalRandom.current().nextDouble() < rate;
    }

    private TraceContext safeTrace() {
        try {
            TraceContext ctx = traceProvider.currentTrace();
            return ctx != null ? ctx : TraceContext.empty();
        } catch (Throwable ex) {
            return TraceContext.empty();
        }
    }

    private List<StackFrameInfo> safeStack() {
        try {
            return StackTraceCapture.capture(config.applicationPackages(), config.maxStackDepth());
        } catch (Throwable ex) {
            return List.of();
        }
    }

    private PoolMetricsSnapshot safePoolMetrics(String alias) {
        try {
            return poolMetricsProvider.snapshot(alias);
        } catch (Throwable ex) {
            return null;
        }
    }

    private static String normalizeMethod(String method) {
        return (method == null || method.isBlank()) ? "UNKNOWN" : method.trim().toUpperCase();
    }

    /**
     * Handle representing an in-flight inspected outbound HTTP call.
     */
    public interface InspectionHandle {
        InspectionHandle NOOP = new InspectionHandle() {
            @Override
            public void complete(CallOutcome outcome, Integer statusCode, String exceptionType) {
            }

            @Override
            public boolean isActive() {
                return false;
            }
        };

        void complete(CallOutcome outcome, Integer statusCode, String exceptionType);

        default void completeSuccess(int statusCode) {
            complete(statusCode >= 400 ? CallOutcome.HTTP_ERROR : CallOutcome.SUCCESS, statusCode, null);
        }

        default void completeFailure(CallOutcome outcome, Throwable error) {
            complete(outcome, null, error != null ? error.getClass().getName() : null);
        }

        default boolean isActive() {
            return true;
        }
    }

    private static final class ActiveInspectionHandle implements InspectionHandle {
        private final BoundaryInspector inspector;
        private final String callId;
        private final HttpCallRequest request;
        private final UrlSanitizer.SanitizedDestination destination;
        private final TransactionSnapshot tx;
        private final EvidenceLevel evidence;
        private final TraceContext trace;
        private final List<StackFrameInfo> stack;
        private final String dataSourceAlias;
        private final ConnectionLease lease;
        private final long dispatchNanos;
        private volatile boolean completed;

        ActiveInspectionHandle(
                BoundaryInspector inspector,
                String callId,
                HttpCallRequest request,
                UrlSanitizer.SanitizedDestination destination,
                TransactionSnapshot tx,
                EvidenceLevel evidence,
                TraceContext trace,
                List<StackFrameInfo> stack,
                String dataSourceAlias,
                ConnectionLease lease,
                long dispatchNanos
        ) {
            this.inspector = inspector;
            this.callId = callId;
            this.request = request;
            this.destination = destination;
            this.tx = tx;
            this.evidence = evidence;
            this.trace = trace;
            this.stack = stack;
            this.dataSourceAlias = dataSourceAlias;
            this.lease = lease;
            this.dispatchNanos = dispatchNanos;
        }

        @Override
        public void complete(CallOutcome outcome, Integer statusCode, String exceptionType) {
            if (completed) {
                return;
            }
            synchronized (this) {
                if (completed) {
                    return;
                }
                completed = true;
            }
            try {
                inspector.completeCall(this, outcome, statusCode, exceptionType);
            } catch (Throwable ex) {
                log.debug("Failed to complete inspection handle (suppressed): {}", ex.getClass().getName());
            }
        }
    }
}
