package io.github.adithyaneurallab.tbi.core.anomaly;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class AnomalyDetectorTest {

    @Test
    void detectsOutlierOnlyAfterMinSamplesAndRespectsControls() {
        AnomalyDetector detector = new AnomalyDetector(10, 3.0, 5_000_000.0, 64);

        // First 10 samples around 10-12ms build baseline (never alert before minSamples)
        for (int i = 0; i < 12; i++) {
            long val = 10_000_000L + (i % 3) * 1_000_000L;
            assertThat(detector.observe(AnomalyDetector.MetricKind.HTTP_DURATION, "GET api/orders", val)).isEmpty();
        }

        // Extreme spike at 200ms should trigger statistical anomaly
        var alert = detector.observe(AnomalyDetector.MetricKind.HTTP_DURATION, "GET api/orders", 200_000_000L);
        assertThat(alert).isPresent();
        assertThat(alert.get().zScore()).isGreaterThan(3.0);
        assertThat(alert.get().note()).contains("not proof of pool exhaustion");
    }
}
