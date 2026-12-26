package io.github.adithyaneurallab.tbi.core.report;

import io.github.adithyaneurallab.tbi.core.model.BoundaryEvent;
import io.github.adithyaneurallab.tbi.core.model.ConnectionHoldSnapshot;
import io.github.adithyaneurallab.tbi.core.model.PoolMetricsSnapshot;
import io.github.adithyaneurallab.tbi.core.model.Severity;
import io.github.adithyaneurallab.tbi.core.model.StackFrameInfo;
import io.github.adithyaneurallab.tbi.core.spi.BoundaryEventListener;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;

/**
 * Emits structured JSON log lines using SLF4J with zero external JSON dependencies.
 * Never logs credentials, query strings, headers, bodies, or raw exception messages.
 */
public final class StructuredJsonLogger implements BoundaryEventListener {

    private static final Logger log = LoggerFactory.getLogger("io.github.adithyaneurallab.tbi.BoundaryEvent");

    @Override
    public void onEvent(BoundaryEvent event) {
        String json = toJson(event);
        if (event.severity() == Severity.HIGH || event.severity() == Severity.CRITICAL) {
            log.error("{}", json);
        } else if (event.severity() == Severity.WARN) {
            log.warn("{}", json);
        } else {
            log.info("{}", json);
        }
    }

    public static String toJson(BoundaryEvent e) {
        StringBuilder sb = new StringBuilder(512);
        sb.append('{');
        appendString(sb, "eventId", e.eventId(), false);
        appendString(sb, "callId", e.callId(), true);
        appendString(sb, "phase", e.phase().name(), true);
        appendString(sb, "timestamp", e.timestamp().toString(), true);
        if (e.traceContext().traceId() != null) {
            appendString(sb, "traceId", e.traceContext().traceId(), true);
        }
        if (e.traceContext().spanId() != null) {
            appendString(sb, "spanId", e.traceContext().spanId(), true);
        }
        if (e.traceContext().parentSpanId() != null) {
            appendString(sb, "parentSpanId", e.traceContext().parentSpanId(), true);
        }
        if (e.traceContext().serviceName() != null) {
            appendString(sb, "serviceName", e.traceContext().serviceName(), true);
        }
        appendString(sb, "httpMethod", e.httpMethod(), true);
        appendString(sb, "destinationHost", e.destinationHost(), true);
        appendString(sb, "routeTemplate", e.routeTemplate(), true);
        appendString(sb, "clientType", e.clientType().name(), true);
        appendString(sb, "evidenceLevel", e.evidenceLevel().name(), true);
        appendString(sb, "severity", e.severity().name(), true);
        appendString(sb, "outcome", e.outcome().name(), true);
        if (e.httpStatusCode() != null) {
            appendNumber(sb, "httpStatusCode", e.httpStatusCode(), true);
        }
        if (e.exceptionType() != null) {
            appendString(sb, "exceptionType", e.exceptionType(), true);
        }
        if (e.httpDurationNanos() != null) {
            appendNumber(sb, "httpDurationMs", roundMs(e.httpDurationNanos()), true);
        }
        appendBoolean(sb, "strictModeBlocked", e.strictModeBlocked(), true);

        // Transaction object
        sb.append(",\"transaction\":{");
        appendString(sb, "state", e.transaction().state().name(), false);
        if (e.transaction().transactionName() != null) {
            appendString(sb, "name", e.transaction().transactionName(), true);
        }
        if (e.transaction().readOnly() != null) {
            appendBoolean(sb, "readOnly", e.transaction().readOnly(), true);
        }
        if (e.transaction().correlationId() != null) {
            appendString(sb, "correlationId", e.transaction().correlationId(), true);
        }
        if (e.transaction().note() != null) {
            appendString(sb, "note", e.transaction().note(), true);
        }
        sb.append('}');

        // Connection hold object
        if (e.dataSourceAlias() != null) {
            appendString(sb, "dataSourceAlias", e.dataSourceAlias(), true);
        }
        ConnectionHoldSnapshot hold = e.connectionHold();
        if (hold != null) {
            sb.append(",\"connectionHold\":{");
            appendString(sb, "dataSourceAlias", hold.dataSourceAlias(), false);
            appendString(sb, "connectionId", hold.connectionId(), true);
            if (hold.elapsedHoldNanosAtDispatch() != null) {
                appendNumber(sb, "elapsedHoldMsAtDispatch", roundMs(hold.elapsedHoldNanosAtDispatch()), true);
            }
            if (hold.finalHoldNanosAfterRelease() != null) {
                appendNumber(sb, "finalHoldMsAfterRelease", roundMs(hold.finalHoldNanosAfterRelease()), true);
            }
            if (hold.overlapNanos() != null) {
                appendNumber(sb, "overlapMs", roundMs(hold.overlapNanos()), true);
            }
            appendBoolean(sb, "stillHeldAtCompletion", hold.stillHeldAtCompletion(), true);
            sb.append('}');
        }

        // Pool metrics object (correlation only)
        PoolMetricsSnapshot pool = e.poolMetrics();
        if (pool != null) {
            sb.append(",\"poolMetrics\":{");
            appendString(sb, "dataSourceAlias", pool.dataSourceAlias(), false);
            appendNumber(sb, "activeConnections", pool.activeConnections(), true);
            appendNumber(sb, "idleConnections", pool.idleConnections(), true);
            appendNumber(sb, "pendingThreads", pool.pendingThreads(), true);
            appendNumber(sb, "totalConnections", pool.totalConnections(), true);
            if (pool.maxConnections() != null) {
                appendNumber(sb, "maxConnections", pool.maxConnections(), true);
            }
            if (pool.lastAcquireLatencyNanos() != null) {
                appendNumber(sb, "lastAcquireLatencyMs", roundMs(pool.lastAcquireLatencyNanos()), true);
            }
            if (pool.provenance() != null) {
                appendString(sb, "provenance", pool.provenance().name(), true);
            }
            sb.append('}');
        }

        // Bounded stack trace
        List<StackFrameInfo> frames = e.stackTrace();
        sb.append(",\"stackTrace\":[");
        for (int i = 0; i < frames.size(); i++) {
            if (i > 0) {
                sb.append(',');
            }
            StackFrameInfo f = frames.get(i);
            sb.append('{');
            appendString(sb, "class", f.className(), false);
            appendString(sb, "method", f.methodName(), true);
            if (f.fileName() != null) {
                appendString(sb, "file", f.fileName(), true);
            }
            appendNumber(sb, "line", f.lineNumber(), true);
            sb.append('}');
        }
        sb.append(']');

        if (e.recommendation() != null) {
            appendString(sb, "recommendation", e.recommendation(), true);
        }
        sb.append('}');
        return sb.toString();
    }

    private static double roundMs(long nanos) {
        return Math.round((nanos / 1_000_000.0) * 1000.0) / 1000.0;
    }

    private static void appendString(StringBuilder sb, String key, String value, boolean comma) {
        if (comma) {
            sb.append(',');
        }
        sb.append('"').append(escape(key)).append("\":");
        if (value == null) {
            sb.append("null");
        } else {
            sb.append('"').append(escape(value)).append('"');
        }
    }

    private static void appendNumber(StringBuilder sb, String key, Number value, boolean comma) {
        if (comma) {
            sb.append(',');
        }
        sb.append('"').append(escape(key)).append("\":").append(value);
    }

    private static void appendBoolean(StringBuilder sb, String key, boolean value, boolean comma) {
        if (comma) {
            sb.append(',');
        }
        sb.append('"').append(escape(key)).append("\":").append(value);
    }

    private static String escape(String s) {
        StringBuilder out = new StringBuilder(s.length() + 8);
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"' -> out.append("\\\"");
                case '\\' -> out.append("\\\\");
                case '\b' -> out.append("\\b");
                case '\f' -> out.append("\\f");
                case '\n' -> out.append("\\n");
                case '\r' -> out.append("\\r");
                case '\t' -> out.append("\\t");
                default -> {
                    if (c < 0x20) {
                        out.append(String.format("\\u%04x", (int) c));
                    } else {
                        out.append(c);
                    }
                }
            }
        }
        return out.toString();
    }
}
