package io.github.adithyaneurallab.tbi.starter;

import io.github.adithyaneurallab.tbi.core.config.InspectorConfig;
import io.github.adithyaneurallab.tbi.core.model.ClientType;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * Configuration properties for Transaction Boundary Inspector under prefix {@code tbi}.
 */
@ConfigurationProperties(prefix = "tbi")
public class TransactionBoundaryInspectorProperties {

    /** Master enable/disable switch. */
    private boolean enabled = true;

    /** Enabled HTTP client types. */
    private Set<ClientType> enabledClients = EnumSet.allOf(ClientType.class);

    /** Application package prefixes used to bound captured stack traces. */
    private List<String> applicationPackages = List.of();

    /** Substrings or hostnames to exclude from inspection (e.g., localhost actuator endpoints). */
    private List<String> excludedDestinations = List.of();

    /** Duration threshold after which a confirmed CONNECTION_HELD call escalates to HIGH severity. */
    private Duration connectionHeldThreshold = Duration.ofMillis(200);

    /** Maximum number of application stack frames captured per event. */
    private int maxStackDepth = 8;

    /** Sampling rate in [0.0, 1.0]. Defaults to 1.0 (inspect all calls). */
    private double samplingRate = 1.0;

    /** Whether to emit INFO events for outbound calls executed outside any transaction. */
    private boolean emitInactiveCalls = false;

    /** Test-only strict mode that blocks offending calls prior to dispatch. Defaults to false (observation only). */
    private boolean strictMode = false;

    /** Block on TRANSACTION_ACTIVE when strict mode is enabled. */
    private boolean strictModeBlockOnTransactionActive = true;

    /** Block on CONNECTION_HELD when strict mode is enabled. */
    private boolean strictModeBlockOnConnectionHeld = true;

    /** Block on UNKNOWN transaction state when strict mode is enabled. */
    private boolean strictModeBlockOnUnknown = false;

    /** Emit structured JSON logs via SLF4J. */
    private boolean structuredJsonLogging = true;

    /** Wrap DataSource beans automatically to track connection checkouts and logical closes. */
    private boolean wrapDataSources = true;

    /** Enable SQL execution timing with redacted literals inside wrapped DataSources. */
    private boolean sqlTimingEnabled = true;

    /** Maximum number of completed transaction timelines retained in memory. */
    private int maxCompletedTimelines = 256;

    /** Maximum events recorded per transaction timeline. */
    private int maxEventsPerTimeline = 128;

    /** Transaction duration warning threshold. */
    private Duration slowTransactionWarnThreshold = Duration.ofMillis(500);

    /** Transaction duration critical threshold. */
    private Duration slowTransactionCriticalThreshold = Duration.ofSeconds(2);

    /** Threshold after which an active transaction is flagged as a suspected leak. */
    private Duration transactionLeakThreshold = Duration.ofSeconds(30);

    /** Repeated calls to the same route inside one transaction before warning. */
    private int repeatedCallWarnThreshold = 2;

    /** Repeated calls to the same route inside one transaction before N+1 critical finding. */
    private int nPlusOneThreshold = 4;

    /** Minimum samples required before anomaly detection begins alerting. */
    private int anomalyMinSamples = 30;

    /** Z-score threshold for statistical anomaly detection. */
    private double anomalyZScoreThreshold = 3.0;

    /** Additional regex patterns to redact from sanitized SQL and free-text fields. */
    private List<String> redactionPatterns = List.of();

    /** Enable bounded non-blocking async event dispatching. */
    private boolean asyncDispatchEnabled = false;

    /** Queue capacity when async dispatching is enabled. */
    private int asyncQueueCapacity = 1024;

    public InspectorConfig toConfig() {
        return InspectorConfig.builder()
                .enabled(enabled)
                .enabledClients(enabledClients)
                .applicationPackages(applicationPackages)
                .excludedDestinations(excludedDestinations)
                .connectionHeldThreshold(connectionHeldThreshold)
                .maxStackDepth(maxStackDepth)
                .samplingRate(samplingRate)
                .emitInactiveCalls(emitInactiveCalls)
                .strictMode(strictMode)
                .strictModeBlockOnTransactionActive(strictModeBlockOnTransactionActive)
                .strictModeBlockOnConnectionHeld(strictModeBlockOnConnectionHeld)
                .strictModeBlockOnUnknown(strictModeBlockOnUnknown)
                .structuredJsonLogging(structuredJsonLogging)
                .build();
    }

    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean enabled) { this.enabled = enabled; }

    public Set<ClientType> getEnabledClients() { return enabledClients; }
    public void setEnabledClients(Set<ClientType> enabledClients) { this.enabledClients = enabledClients; }

    public List<String> getApplicationPackages() { return applicationPackages; }
    public void setApplicationPackages(List<String> applicationPackages) { this.applicationPackages = applicationPackages; }

    public List<String> getExcludedDestinations() { return excludedDestinations; }
    public void setExcludedDestinations(List<String> excludedDestinations) { this.excludedDestinations = excludedDestinations; }

    public Duration getConnectionHeldThreshold() { return connectionHeldThreshold; }
    public void setConnectionHeldThreshold(Duration connectionHeldThreshold) { this.connectionHeldThreshold = connectionHeldThreshold; }

    public int getMaxStackDepth() { return maxStackDepth; }
    public void setMaxStackDepth(int maxStackDepth) { this.maxStackDepth = maxStackDepth; }

    public double getSamplingRate() { return samplingRate; }
    public void setSamplingRate(double samplingRate) { this.samplingRate = samplingRate; }

    public boolean isEmitInactiveCalls() { return emitInactiveCalls; }
    public void setEmitInactiveCalls(boolean emitInactiveCalls) { this.emitInactiveCalls = emitInactiveCalls; }

    public boolean isStrictMode() { return strictMode; }
    public void setStrictMode(boolean strictMode) { this.strictMode = strictMode; }

    public boolean isStrictModeBlockOnTransactionActive() { return strictModeBlockOnTransactionActive; }
    public void setStrictModeBlockOnTransactionActive(boolean v) { this.strictModeBlockOnTransactionActive = v; }

    public boolean isStrictModeBlockOnConnectionHeld() { return strictModeBlockOnConnectionHeld; }
    public void setStrictModeBlockOnConnectionHeld(boolean v) { this.strictModeBlockOnConnectionHeld = v; }

    public boolean isStrictModeBlockOnUnknown() { return strictModeBlockOnUnknown; }
    public void setStrictModeBlockOnUnknown(boolean v) { this.strictModeBlockOnUnknown = v; }

    public boolean isStructuredJsonLogging() { return structuredJsonLogging; }
    public void setStructuredJsonLogging(boolean structuredJsonLogging) { this.structuredJsonLogging = structuredJsonLogging; }

    public boolean isWrapDataSources() { return wrapDataSources; }
    public void setWrapDataSources(boolean wrapDataSources) { this.wrapDataSources = wrapDataSources; }

    public boolean isSqlTimingEnabled() { return sqlTimingEnabled; }
    public void setSqlTimingEnabled(boolean sqlTimingEnabled) { this.sqlTimingEnabled = sqlTimingEnabled; }

    public int getMaxCompletedTimelines() { return maxCompletedTimelines; }
    public void setMaxCompletedTimelines(int maxCompletedTimelines) { this.maxCompletedTimelines = maxCompletedTimelines; }

    public int getMaxEventsPerTimeline() { return maxEventsPerTimeline; }
    public void setMaxEventsPerTimeline(int maxEventsPerTimeline) { this.maxEventsPerTimeline = maxEventsPerTimeline; }

    public Duration getSlowTransactionWarnThreshold() { return slowTransactionWarnThreshold; }
    public void setSlowTransactionWarnThreshold(Duration d) { this.slowTransactionWarnThreshold = d; }

    public Duration getSlowTransactionCriticalThreshold() { return slowTransactionCriticalThreshold; }
    public void setSlowTransactionCriticalThreshold(Duration d) { this.slowTransactionCriticalThreshold = d; }

    public Duration getTransactionLeakThreshold() { return transactionLeakThreshold; }
    public void setTransactionLeakThreshold(Duration d) { this.transactionLeakThreshold = d; }

    public int getRepeatedCallWarnThreshold() { return repeatedCallWarnThreshold; }
    public void setRepeatedCallWarnThreshold(int v) { this.repeatedCallWarnThreshold = v; }

    public int getNPlusOneThreshold() { return nPlusOneThreshold; }
    public void setNPlusOneThreshold(int v) { this.nPlusOneThreshold = v; }

    public int getAnomalyMinSamples() { return anomalyMinSamples; }
    public void setAnomalyMinSamples(int v) { this.anomalyMinSamples = v; }

    public double getAnomalyZScoreThreshold() { return anomalyZScoreThreshold; }
    public void setAnomalyZScoreThreshold(double v) { this.anomalyZScoreThreshold = v; }

    public List<String> getRedactionPatterns() { return redactionPatterns; }
    public void setRedactionPatterns(List<String> v) { this.redactionPatterns = v; }

    public boolean isAsyncDispatchEnabled() { return asyncDispatchEnabled; }
    public void setAsyncDispatchEnabled(boolean v) { this.asyncDispatchEnabled = v; }

    public int getAsyncQueueCapacity() { return asyncQueueCapacity; }
    public void setAsyncQueueCapacity(int v) { this.asyncQueueCapacity = v; }
}
