package io.github.adithyaneurallab.tbi.core.config;

import io.github.adithyaneurallab.tbi.core.model.ClientType;

import java.time.Duration;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Immutable configuration for {@code BoundaryInspector}.
 * Defaults are conservative and observation-only.
 */
public record InspectorConfig(
        boolean enabled,
        Set<ClientType> enabledClients,
        List<String> applicationPackages,
        List<String> excludedDestinations,
        Duration connectionHeldThreshold,
        int maxStackDepth,
        double samplingRate,
        boolean emitInactiveCalls,
        boolean strictMode,
        boolean strictModeBlockOnTransactionActive,
        boolean strictModeBlockOnConnectionHeld,
        boolean strictModeBlockOnUnknown,
        boolean structuredJsonLogging
) {
    public InspectorConfig {
        enabledClients = enabledClients != null ? Set.copyOf(enabledClients) : EnumSet.allOf(ClientType.class);
        applicationPackages = applicationPackages != null ? List.copyOf(applicationPackages) : List.of();
        excludedDestinations = excludedDestinations != null ? List.copyOf(excludedDestinations) : List.of();
        connectionHeldThreshold = connectionHeldThreshold != null ? connectionHeldThreshold : Duration.ofMillis(200);
        if (maxStackDepth < 0) {
            throw new IllegalArgumentException("maxStackDepth must be >= 0");
        }
        if (samplingRate < 0.0 || samplingRate > 1.0) {
            throw new IllegalArgumentException("samplingRate must be between 0.0 and 1.0");
        }
    }

    public static Builder builder() {
        return new Builder();
    }

    public static InspectorConfig defaults() {
        return builder().build();
    }

    public static final class Builder {
        private boolean enabled = true;
        private Set<ClientType> enabledClients = EnumSet.allOf(ClientType.class);
        private List<String> applicationPackages = List.of();
        private List<String> excludedDestinations = List.of();
        private Duration connectionHeldThreshold = Duration.ofMillis(200);
        private int maxStackDepth = 8;
        private double samplingRate = 1.0;
        private boolean emitInactiveCalls = false;
        private boolean strictMode = false;
        private boolean strictModeBlockOnTransactionActive = true;
        private boolean strictModeBlockOnConnectionHeld = true;
        private boolean strictModeBlockOnUnknown = false;
        private boolean structuredJsonLogging = true;

        public Builder enabled(boolean enabled) {
            this.enabled = enabled;
            return this;
        }

        public Builder enabledClients(Set<ClientType> enabledClients) {
            this.enabledClients = Objects.requireNonNull(enabledClients);
            return this;
        }

        public Builder applicationPackages(List<String> applicationPackages) {
            this.applicationPackages = Objects.requireNonNull(applicationPackages);
            return this;
        }

        public Builder excludedDestinations(List<String> excludedDestinations) {
            this.excludedDestinations = Objects.requireNonNull(excludedDestinations);
            return this;
        }

        public Builder connectionHeldThreshold(Duration connectionHeldThreshold) {
            this.connectionHeldThreshold = Objects.requireNonNull(connectionHeldThreshold);
            return this;
        }

        public Builder maxStackDepth(int maxStackDepth) {
            this.maxStackDepth = maxStackDepth;
            return this;
        }

        public Builder samplingRate(double samplingRate) {
            this.samplingRate = samplingRate;
            return this;
        }

        public Builder emitInactiveCalls(boolean emitInactiveCalls) {
            this.emitInactiveCalls = emitInactiveCalls;
            return this;
        }

        public Builder strictMode(boolean strictMode) {
            this.strictMode = strictMode;
            return this;
        }

        public Builder strictModeBlockOnTransactionActive(boolean block) {
            this.strictModeBlockOnTransactionActive = block;
            return this;
        }

        public Builder strictModeBlockOnConnectionHeld(boolean block) {
            this.strictModeBlockOnConnectionHeld = block;
            return this;
        }

        public Builder strictModeBlockOnUnknown(boolean block) {
            this.strictModeBlockOnUnknown = block;
            return this;
        }

        public Builder structuredJsonLogging(boolean structuredJsonLogging) {
            this.structuredJsonLogging = structuredJsonLogging;
            return this;
        }

        public InspectorConfig build() {
            return new InspectorConfig(
                    enabled,
                    enabledClients,
                    applicationPackages,
                    excludedDestinations,
                    connectionHeldThreshold,
                    maxStackDepth,
                    samplingRate,
                    emitInactiveCalls,
                    strictMode,
                    strictModeBlockOnTransactionActive,
                    strictModeBlockOnConnectionHeld,
                    strictModeBlockOnUnknown,
                    structuredJsonLogging
            );
        }
    }
}
