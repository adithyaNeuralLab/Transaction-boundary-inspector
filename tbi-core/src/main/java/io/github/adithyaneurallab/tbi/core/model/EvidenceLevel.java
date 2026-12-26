package io.github.adithyaneurallab.tbi.core.model;

/**
 * Describes the strength of evidence linking an outbound HTTP call or async boundary to database
 * resource usage.
 *
 * <p><strong>Important:</strong> {@link #TRANSACTION_ACTIVE} does <em>not</em> prove that a
 * physical or pooled JDBC connection is checked out. Frameworks such as Spring JDBC/JPA often
 * acquire connections lazily upon the first SQL statement or flush.
 */
public enum EvidenceLevel {
    /** No active database transaction was detected at dispatch time. */
    INACTIVE,
    /**
     * A database transaction is active, but no JDBC connection checkout was confirmed as held
     * for this transaction (for example, lazy acquisition or unwrapped DataSource).
     */
    TRANSACTION_ACTIVE,
    /**
     * A JDBC connection obtained from an instrumented DataSource is demonstrably checked out
     * and not yet logically closed when the outbound HTTP call was dispatched or executed.
     */
    CONNECTION_HELD,
    /**
     * An asynchronous task was submitted from inside an active transaction and explicitly
     * carried an inherited transaction correlation identifier across a thread boundary.
     * Does <em>not</em> assume thread-local propagation occurred.
     */
    ASYNC_INHERITED,
    /**
     * An asynchronous task ran independently on another thread without an active thread-local
     * transaction, even if it was originally submitted while a transaction was active.
     */
    ASYNC_INDEPENDENT,
    /**
     * Transaction state could not be reliably determined (for example, unsupported reactive
     * transaction API or missing context propagation). Reported explicitly rather than treated
     * as {@link #INACTIVE}.
     */
    UNKNOWN
}
