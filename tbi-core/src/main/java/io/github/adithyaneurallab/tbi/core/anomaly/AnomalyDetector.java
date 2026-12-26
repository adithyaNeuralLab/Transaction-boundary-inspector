package io.github.adithyaneurallab.tbi.core.anomaly;

import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Bounded online statistical anomaly detector using Welford's algorithm to maintain rolling
 * baselines for transaction duration, HTTP duration, and connection hold time.
 *
 * <p><strong>Important:</strong> Detected anomalies are <em>statistical estimates</em> with
 * minimum-sample and z-score false-positive controls. They must <strong>never</strong> be
 * interpreted as confirmed connection pool exhaustion.
 */
public final class AnomalyDetector {

    public enum MetricKind {
        TRANSACTION_DURATION,
        HTTP_DURATION,
        CONNECTION_HOLD
    }

    public record AnomalyReport(
            MetricKind metric,
            String key,
            long observedNanos,
            double baselineMeanNanos,
            double baselineStdDevNanos,
            double zScore,
            long sampleCount,
            String note
    ) {
    }

    private final int minSampleCount;
    private final double zScoreThreshold;
    private final double minAbsoluteDeltaNanos;
    private final int maxKeys;
    private final ConcurrentHashMap<String, RunningStats> baselines = new ConcurrentHashMap<>();

    public AnomalyDetector() {
        this(30, 3.0, 10_000_000.0, 512);
    }

    public AnomalyDetector(int minSampleCount, double zScoreThreshold, double minAbsoluteDeltaNanos, int maxKeys) {
        this.minSampleCount = Math.max(5, minSampleCount);
        this.zScoreThreshold = Math.max(1.5, zScoreThreshold);
        this.minAbsoluteDeltaNanos = Math.max(0.0, minAbsoluteDeltaNanos);
        this.maxKeys = Math.max(16, maxKeys);
    }

    /**
     * Records a duration sample and returns an {@link AnomalyReport} only when the baseline has
     * reached {@code minSampleCount}, the z-score exceeds {@code zScoreThreshold}, and the
     * absolute deviation exceeds {@code minAbsoluteDeltaNanos}.
     */
    public Optional<AnomalyReport> observe(MetricKind kind, String key, long durationNanos) {
        if (durationNanos < 0) {
            return Optional.empty();
        }
        String compositeKey = kind.name() + ":" + (key == null || key.isBlank() ? "default" : key);
        if (!baselines.containsKey(compositeKey) && baselines.size() >= maxKeys) {
            return Optional.empty();
        }
        RunningStats stats = baselines.computeIfAbsent(compositeKey, k -> new RunningStats());
        return stats.observeAndEvaluate(kind, key, durationNanos, minSampleCount, zScoreThreshold, minAbsoluteDeltaNanos);
    }

    public int trackedSeriesCount() {
        return baselines.size();
    }

    private static final class RunningStats {
        private long count;
        private double mean;
        private double m2;

        synchronized Optional<AnomalyReport> observeAndEvaluate(
                MetricKind kind,
                String key,
                long value,
                int minSamples,
                double zThreshold,
                double minAbsDelta
        ) {
            Optional<AnomalyReport> report = Optional.empty();
            if (count >= minSamples) {
                double variance = count > 1 ? m2 / (count - 1) : 0.0;
                double stdDev = Math.sqrt(Math.max(0.0, variance));
                double delta = value - mean;
                if (stdDev > 0.0 && delta >= minAbsDelta) {
                    double z = delta / stdDev;
                    if (z >= zThreshold) {
                        report = Optional.of(new AnomalyReport(
                                kind,
                                key,
                                value,
                                mean,
                                stdDev,
                                Math.round(z * 100.0) / 100.0,
                                count,
                                "Statistical duration anomaly above rolling baseline (not proof of pool exhaustion)."
                        ));
                    }
                }
            }
            // Welford online update
            count++;
            double d = value - mean;
            mean += d / count;
            double d2 = value - mean;
            m2 += d * d2;
            return report;
        }
    }
}
