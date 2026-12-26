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
}
