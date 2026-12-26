package io.github.adithyaneurallab.tbi.core.alert;

/**
 * Pluggable notification SPI allowing applications to forward alerts to Spring events,
 * Slack, PagerDuty, webhooks, or custom sinks without hard-coding external services in TBI.
 */
@FunctionalInterface
public interface AlertNotifier {
    void notify(AlertEvent alert);
}
