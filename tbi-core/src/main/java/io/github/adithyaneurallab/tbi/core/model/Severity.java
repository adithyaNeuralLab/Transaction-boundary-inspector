package io.github.adithyaneurallab.tbi.core.model;

/**
 * Configurable risk severity assigned to a {@link BoundaryEvent} or diagnostic finding.
 *
 * <p>Severity communicates <em>risk</em> of holding database transactions or connections across
 * remote I/O; it is <strong>not</strong> proof of connection pool exhaustion.
 */
public enum Severity {
    /** Informational signal (e.g., call outside a transaction when configured to emit). */
    INFO,
    /** Warning signal (e.g., outbound call inside an active transaction or unknown state). */
    WARN,
    /**
     * Elevated risk signal (e.g., connection confirmed held and call duration exceeded the
     * configured threshold, or repeated remote calls inside one transaction).
     */
    HIGH,
    /**
     * Critical risk signal (e.g., policy rule escalation, severe slow transaction, suspected leak,
     * or extreme statistical anomaly). Still represents risk rather than confirmed pool exhaustion.
     */
    CRITICAL
}
