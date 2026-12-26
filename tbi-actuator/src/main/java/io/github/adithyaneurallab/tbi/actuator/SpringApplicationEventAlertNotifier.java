package io.github.adithyaneurallab.tbi.actuator;

import io.github.adithyaneurallab.tbi.core.alert.AlertEvent;
import io.github.adithyaneurallab.tbi.core.alert.AlertNotifier;
import org.springframework.context.ApplicationEvent;
import org.springframework.context.ApplicationEventPublisher;

/**
 * {@link AlertNotifier} bridge that publishes TBI alerts as standard Spring
 * {@link ApplicationEvent}s so applications can wire email, Slack, PagerDuty, or custom listeners
 * without hard-coding external services into the library.
 */
public class SpringApplicationEventAlertNotifier implements AlertNotifier {

    private final ApplicationEventPublisher publisher;

    public SpringApplicationEventAlertNotifier(ApplicationEventPublisher publisher) {
        this.publisher = publisher;
    }

    @Override
    public void notify(AlertEvent alert) {
        if (publisher != null && alert != null) {
            publisher.publishEvent(new BoundaryAlertApplicationEvent(this, alert));
        }
    }

    public static final class BoundaryAlertApplicationEvent extends ApplicationEvent {
        private final AlertEvent alert;

        public BoundaryAlertApplicationEvent(Object source, AlertEvent alert) {
            super(source);
            this.alert = alert;
        }

        public AlertEvent getAlert() {
            return alert;
        }
    }
}
