package io.github.adithyaneurallab.tbi.core.policy;

import io.github.adithyaneurallab.tbi.core.model.ClientType;
import io.github.adithyaneurallab.tbi.core.model.EvidenceLevel;
import io.github.adithyaneurallab.tbi.core.model.Severity;
import io.github.adithyaneurallab.tbi.core.model.TransactionSnapshot;

import java.time.Duration;
import java.util.List;
import java.util.Set;

/**
 * Pluggable policy rule evaluated against outbound HTTP calls and transaction boundaries.
 */
public record BoundaryRule(
        String name,
        Set<TransactionSnapshot.TxState> txStates,
        Set<EvidenceLevel> evidenceLevels,
        Set<ClientType> clientTypes,
        List<String> destinationContains,
        Set<String> httpMethods,
        Duration minTransactionDuration,
        Duration minConnectionHoldDuration,
        List<String> excludedPackages,
        Severity severity,
        boolean blockInStrictMode
) {
    public boolean matches(RuleContext ctx) {
        if (txStates != null && !txStates.isEmpty() && !txStates.contains(ctx.txState())) {
            return false;
        }
        if (evidenceLevels != null && !evidenceLevels.isEmpty() && !evidenceLevels.contains(ctx.evidenceLevel())) {
            return false;
        }
        if (clientTypes != null && !clientTypes.isEmpty() && !clientTypes.contains(ctx.clientType())) {
            return false;
        }
        if (httpMethods != null && !httpMethods.isEmpty()
                && (ctx.httpMethod() == null || !httpMethods.contains(ctx.httpMethod().toUpperCase()))) {
            return false;
        }
        if (destinationContains != null && !destinationContains.isEmpty()) {
            String dest = ((ctx.destinationHost() != null ? ctx.destinationHost() : "")
                    + (ctx.routeTemplate() != null ? ctx.routeTemplate() : "")).toLowerCase();
            boolean any = false;
            for (String pattern : destinationContains) {
                if (pattern != null && dest.contains(pattern.toLowerCase())) {
                    any = true;
                    break;
                }
            }
            if (!any) {
                return false;
            }
        }
        if (minTransactionDuration != null
                && (ctx.transactionDurationNanos() == null
                || ctx.transactionDurationNanos() < minTransactionDuration.toNanos())) {
            return false;
        }
        if (minConnectionHoldDuration != null
                && (ctx.connectionHoldNanos() == null
                || ctx.connectionHoldNanos() < minConnectionHoldDuration.toNanos())) {
            return false;
        }
        if (excludedPackages != null && !excludedPackages.isEmpty() && ctx.callerClassName() != null) {
            for (String pkg : excludedPackages) {
                if (pkg != null && !pkg.isBlank() && ctx.callerClassName().startsWith(pkg)) {
                    return false;
                }
            }
        }
        return true;
    }

    public record RuleContext(
            TransactionSnapshot.TxState txState,
            EvidenceLevel evidenceLevel,
            ClientType clientType,
            String destinationHost,
            String routeTemplate,
            String httpMethod,
            Long transactionDurationNanos,
            Long connectionHoldNanos,
            String callerClassName
    ) {
    }
}
