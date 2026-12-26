package io.github.adithyaneurallab.tbi.core.timeline;

import io.github.adithyaneurallab.tbi.core.model.CallOutcome;
import io.github.adithyaneurallab.tbi.core.model.EvidenceLevel;
import io.github.adithyaneurallab.tbi.core.model.Severity;
import io.github.adithyaneurallab.tbi.core.timeline.TransactionTimeline.DiagnosticFinding;
import io.github.adithyaneurallab.tbi.core.timeline.TransactionTimeline.TimelineEvent;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Bounded, thread-safe Transaction Timeline Engine that reconstructs the complete lifecycle of
 * each transaction using monotonic timestamps and a unique correlation identifier.
 *
 * <p>Automatically detects:
 * <ul>
 *     <li>Slow transactions (configurable warning &amp; critical thresholds)</li>
 *     <li>Suspected transaction leaks / unusually long-lived active transactions</li>
 *     <li>Repeated remote-call destinations &amp; configurable N+1-style outbound-call heuristics</li>
 *     <li>Multiple outbound HTTP calls inside one transaction</li>
 * </ul>
 */
public final class TransactionTimelineEngine {

    private final int maxCompletedTimelines;
    private final int maxEventsPerTimeline;
    private final Duration slowWarnThreshold;
    private final Duration slowCriticalThreshold;
    private final Duration leakThreshold;
    private final int repeatedCallWarnThreshold;
    private final int nPlusOneThreshold;

    private final ConcurrentHashMap<String, MutableTimeline> active = new ConcurrentHashMap<>();
    private final ConcurrentLinkedQueue<TransactionTimeline> completed = new ConcurrentLinkedQueue<>();
    private final AtomicInteger completedCount = new AtomicInteger(0);

    public TransactionTimelineEngine() {
        this(256, 128, Duration.ofMillis(500), Duration.ofSeconds(2), Duration.ofSeconds(30), 2, 4);
    }

    public TransactionTimelineEngine(
            int maxCompletedTimelines,
            int maxEventsPerTimeline,
            Duration slowWarnThreshold,
            Duration slowCriticalThreshold,
            Duration leakThreshold,
            int repeatedCallWarnThreshold,
            int nPlusOneThreshold
    ) {
        this.maxCompletedTimelines = Math.max(16, maxCompletedTimelines);
        this.maxEventsPerTimeline = Math.max(16, maxEventsPerTimeline);
        this.slowWarnThreshold = slowWarnThreshold != null ? slowWarnThreshold : Duration.ofMillis(500);
        this.slowCriticalThreshold = slowCriticalThreshold != null ? slowCriticalThreshold : Duration.ofSeconds(2);
        this.leakThreshold = leakThreshold != null ? leakThreshold : Duration.ofSeconds(30);
        this.repeatedCallWarnThreshold = Math.max(2, repeatedCallWarnThreshold);
        this.nPlusOneThreshold = Math.max(2, nPlusOneThreshold);
    }

    public void onTransactionBegin(String correlationId, String name, Boolean readOnly) {
        if (correlationId == null || correlationId.isBlank()) {
            return;
        }
        long now = System.nanoTime();
        MutableTimeline tl = active.computeIfAbsent(
                correlationId,
                id -> new MutableTimeline(id, name, readOnly, Instant.now(), now, maxEventsPerTimeline)
        );
        tl.addEvent(TimelineEvent.Type.TX_BEGIN, now, null, name != null ? name : "transaction",
                null, EvidenceLevel.TRANSACTION_ACTIVE, null, Severity.INFO);
    }

    public void onConnectionAcquired(String correlationId, String dataSourceAlias, String connectionId, long acquireLatencyNanos) {
        MutableTimeline tl = active.get(correlationId);
        if (tl == null) {
            return;
        }
        tl.connectionAcquireCount.incrementAndGet();
        tl.addEvent(TimelineEvent.Type.CONNECTION_ACQUIRED, System.nanoTime(), acquireLatencyNanos,
                connectionId, dataSourceAlias, EvidenceLevel.CONNECTION_HELD, null, Severity.INFO);
    }

    public void onConnectionReleased(String correlationId, String dataSourceAlias, String connectionId, long holdNanos) {
        MutableTimeline tl = active.get(correlationId);
        if (tl == null) {
            return;
        }
        tl.addEvent(TimelineEvent.Type.CONNECTION_RELEASED, System.nanoTime(), holdNanos,
                connectionId, dataSourceAlias, EvidenceLevel.CONNECTION_HELD, null, Severity.INFO);
    }

    public void onSqlExecuted(String correlationId, String dataSourceAlias, String sanitizedSql, long durationNanos) {
        MutableTimeline tl = active.get(correlationId);
        if (tl == null) {
            return;
        }
        tl.sqlExecutionCount.incrementAndGet();
        tl.addEvent(TimelineEvent.Type.SQL_EXECUTED, System.nanoTime(), durationNanos,
                sanitizedSql, dataSourceAlias, EvidenceLevel.CONNECTION_HELD, null, Severity.INFO);
    }

    public void onHttpStart(String correlationId, String method, String host, String routeTemplate, EvidenceLevel evidence, Severity severity) {
        if (correlationId == null) {
            return;
        }
        MutableTimeline tl = active.computeIfAbsent(
                correlationId,
                id -> new MutableTimeline(id, null, null, Instant.now(), System.nanoTime(), maxEventsPerTimeline)
        );
        tl.httpCallCount.incrementAndGet();
        String destKey = method + " " + host + routeTemplate;
        tl.destinationCounts.merge(destKey, 1, Integer::sum);
        tl.addEvent(TimelineEvent.Type.HTTP_START, System.nanoTime(), null,
                destKey, null, evidence, null, severity);
    }

    public void onHttpComplete(String correlationId, String method, String host, String routeTemplate,
                               long durationNanos, EvidenceLevel evidence, CallOutcome outcome, Severity severity) {
        MutableTimeline tl = active.get(correlationId);
        if (tl == null) {
            return;
        }
        tl.addEvent(TimelineEvent.Type.HTTP_COMPLETE, System.nanoTime(), durationNanos,
                method + " " + host + routeTemplate, null, evidence, outcome, severity);
    }

    public void onAsyncSubmitted(String correlationId, String taskLabel, EvidenceLevel evidence) {
        MutableTimeline tl = active.get(correlationId);
        if (tl == null) {
            return;
        }
        tl.asyncTaskCount.incrementAndGet();
        tl.addEvent(TimelineEvent.Type.ASYNC_SUBMITTED, System.nanoTime(), null,
                taskLabel, null, evidence, null, Severity.INFO);
    }

    public void onSynchronizationCallback(String correlationId, TimelineEvent.Type callbackType, String detail) {
        MutableTimeline tl = active.get(correlationId);
        if (tl == null) {
            return;
        }
        tl.addEvent(callbackType, System.nanoTime(), null, detail, null, EvidenceLevel.TRANSACTION_ACTIVE, null, Severity.INFO);
    }

    public TransactionTimeline onTransactionComplete(String correlationId, String status) {
        if (correlationId == null) {
            return null;
        }
        MutableTimeline tl = active.remove(correlationId);
        if (tl == null) {
            return null;
        }
        long endNanos = System.nanoTime();
        TransactionTimeline snapshot = buildSnapshot(tl, endNanos, Instant.now(), true, status);
        recordCompleted(snapshot);
        return snapshot;
    }

    public Optional<TransactionTimeline> findByCorrelationId(String correlationId) {
        MutableTimeline activeTl = active.get(correlationId);
        if (activeTl != null) {
            return Optional.of(buildSnapshot(activeTl, System.nanoTime(), null, false, "ACTIVE"));
        }
        for (TransactionTimeline tl : completed) {
            if (correlationId.equals(tl.correlationId())) {
                return Optional.of(tl);
            }
        }
        return Optional.empty();
    }

    public List<TransactionTimeline> getRecentCompleted() {
        List<TransactionTimeline> list = new ArrayList<>(completed);
        Collections.reverse(list);
        return list;
    }

    public List<TransactionTimeline> getActiveTimelines() {
        long now = System.nanoTime();
        List<TransactionTimeline> list = new ArrayList<>(active.size());
        for (MutableTimeline tl : active.values()) {
            list.add(buildSnapshot(tl, now, null, false, "ACTIVE"));
        }
        return list;
    }

    public List<TransactionTimeline> getSuspectedLeaks() {
        long now = System.nanoTime();
        long leakNanos = leakThreshold.toNanos();
        List<TransactionTimeline> leaks = new ArrayList<>();
        for (MutableTimeline tl : active.values()) {
            if (now - tl.startNanos >= leakNanos) {
                leaks.add(buildSnapshot(tl, now, null, false, "SUSPECTED_LEAK"));
            }
        }
        return leaks;
    }

    public int activeCount() {
        return active.size();
    }

    private void recordCompleted(TransactionTimeline snapshot) {
        completed.add(snapshot);
        int size = completedCount.incrementAndGet();
        while (size > maxCompletedTimelines) {
            if (completed.poll() != null) {
                size = completedCount.decrementAndGet();
            } else {
                break;
            }
        }
    }

    private TransactionTimeline buildSnapshot(MutableTimeline tl, long endNanos, Instant completedAt, boolean isComplete, String status) {
        long totalDuration = Math.max(0L, endNanos - tl.startNanos);
        boolean suspectedLeak = !isComplete && totalDuration >= leakThreshold.toNanos();

        List<TimelineEvent> events = new ArrayList<>(tl.events);
        List<DiagnosticFinding> findings = new ArrayList<>();
        Severity highest = Severity.INFO;

        for (TimelineEvent ev : events) {
            if (ev.severity() != null && ev.severity().ordinal() > highest.ordinal()) {
                highest = ev.severity();
            }
        }

        if (suspectedLeak) {
            findings.add(new DiagnosticFinding(
                    "SUSPECTED_TX_LEAK",
                    Severity.CRITICAL,
                    "Transaction has remained active longer than leak threshold (" + leakThreshold.toMillis() + " ms).",
                    "durationMs=" + (totalDuration / 1_000_000.0),
                    "Verify transaction completion, commit/rollback paths, and ensure no blocking I/O or unclosed manual transactions remain active."
            ));
            highest = maxSeverity(highest, Severity.CRITICAL);
        } else if (totalDuration >= slowCriticalThreshold.toNanos()) {
            findings.add(new DiagnosticFinding(
                    "SLOW_TX_CRITICAL",
                    Severity.CRITICAL,
                    "Transaction duration exceeded critical threshold (" + slowCriticalThreshold.toMillis() + " ms).",
                    "durationMs=" + (totalDuration / 1_000_000.0),
                    "Profile SQL statements and move remote HTTP calls outside the transaction boundary."
            ));
            highest = maxSeverity(highest, Severity.CRITICAL);
        } else if (totalDuration >= slowWarnThreshold.toNanos()) {
            findings.add(new DiagnosticFinding(
                    "SLOW_TX_WARN",
                    Severity.WARN,
                    "Transaction duration exceeded warning threshold (" + slowWarnThreshold.toMillis() + " ms).",
                    "durationMs=" + (totalDuration / 1_000_000.0),
                    "Review transaction scope and eliminate unnecessary waiting while the transaction is open."
            ));
            highest = maxSeverity(highest, Severity.WARN);
        }

        // Repeated remote-call & N+1 heuristic detection
        for (Map.Entry<String, Integer> entry : tl.destinationCounts.entrySet()) {
            int count = entry.getValue();
            if (count >= nPlusOneThreshold) {
                findings.add(new DiagnosticFinding(
                        "N_PLUS_ONE_REMOTE_CALL",
                        Severity.CRITICAL,
                        "Detected N+1-style repeated outbound HTTP calls (" + count + "x) to the same route inside a single transaction.",
                        "destination=" + entry.getKey() + ", count=" + count,
                        "Batch remote lookups, prefetch data before opening the transaction, or cache invariant responses."
                ));
                highest = maxSeverity(highest, Severity.CRITICAL);
            } else if (count >= repeatedCallWarnThreshold) {
                findings.add(new DiagnosticFinding(
                        "REPEATED_REMOTE_CALL",
                        Severity.HIGH,
                        "Outbound HTTP route was called " + count + " times inside a single transaction.",
                        "destination=" + entry.getKey() + ", count=" + count,
                        "Deduplicate or batch outbound HTTP calls and move remote I/O outside the transaction."
                ));
                highest = maxSeverity(highest, Severity.HIGH);
            }
        }

        return new TransactionTimeline(
                tl.correlationId,
                tl.transactionName,
                tl.readOnly,
                tl.startedAt,
                completedAt,
                tl.startNanos,
                isComplete ? endNanos : null,
                totalDuration,
                isComplete,
                suspectedLeak,
                status,
                tl.httpCallCount.get(),
                tl.sqlExecutionCount.get(),
                tl.connectionAcquireCount.get(),
                tl.asyncTaskCount.get(),
                List.copyOf(events),
                List.copyOf(findings),
                highest
        );
    }

    private static Severity maxSeverity(Severity a, Severity b) {
        return a.ordinal() >= b.ordinal() ? a : b;
    }

    private static final class MutableTimeline {
        final String correlationId;
        final String transactionName;
        final Boolean readOnly;
        final Instant startedAt;
        final long startNanos;
        final int maxEvents;
        final Deque<TimelineEvent> events = new ArrayDeque<>();
        final Map<String, Integer> destinationCounts = new ConcurrentHashMap<>();
        final AtomicInteger httpCallCount = new AtomicInteger();
        final AtomicInteger sqlExecutionCount = new AtomicInteger();
        final AtomicInteger connectionAcquireCount = new AtomicInteger();
        final AtomicInteger asyncTaskCount = new AtomicInteger();

        MutableTimeline(String correlationId, String transactionName, Boolean readOnly,
                        Instant startedAt, long startNanos, int maxEvents) {
            this.correlationId = correlationId;
            this.transactionName = transactionName;
            this.readOnly = readOnly;
            this.startedAt = startedAt;
            this.startNanos = startNanos;
            this.maxEvents = maxEvents;
        }

        synchronized void addEvent(
                TimelineEvent.Type type,
                long nowNanos,
                Long durationNanos,
                String detail,
                String dataSourceAlias,
                EvidenceLevel evidence,
                CallOutcome outcome,
                Severity severity
        ) {
            if (events.size() >= maxEvents) {
                return;
            }
            events.addLast(new TimelineEvent(
                    type,
                    nowNanos,
                    Math.max(0L, nowNanos - startNanos),
                    durationNanos,
                    detail,
                    dataSourceAlias,
                    evidence,
                    outcome,
                    severity,
                    Thread.currentThread().getId()
            ));
        }
    }
}
