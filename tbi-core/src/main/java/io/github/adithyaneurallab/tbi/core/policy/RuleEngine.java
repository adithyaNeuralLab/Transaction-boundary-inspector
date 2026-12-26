package io.github.adithyaneurallab.tbi.core.policy;

import io.github.adithyaneurallab.tbi.core.model.Severity;
import io.github.adithyaneurallab.tbi.core.policy.BoundaryRule.RuleContext;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Evaluates registered {@link BoundaryRule} instances and returns the highest-severity match.
 */
public final class RuleEngine {

    private final List<BoundaryRule> rules = new CopyOnWriteArrayList<>();

    public RuleEngine() {
    }

    public RuleEngine(List<BoundaryRule> initialRules) {
        if (initialRules != null) {
            rules.addAll(initialRules);
        }
    }

    public void addRule(BoundaryRule rule) {
        if (rule != null) {
            rules.add(rule);
        }
    }

    public List<BoundaryRule> rules() {
        return List.copyOf(rules);
    }

    public Optional<RuleMatch> evaluate(RuleContext ctx) {
        BoundaryRule best = null;
        for (BoundaryRule rule : rules) {
            if (rule.matches(ctx)) {
                if (best == null || rule.severity().ordinal() > best.severity().ordinal()) {
                    best = rule;
                }
            }
        }
        return best != null ? Optional.of(new RuleMatch(best.name(), best.severity(), best.blockInStrictMode())) : Optional.empty();
    }

    public record RuleMatch(String ruleName, Severity severity, boolean blockInStrictMode) {
    }
}
