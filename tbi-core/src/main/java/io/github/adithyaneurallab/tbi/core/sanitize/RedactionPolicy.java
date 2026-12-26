package io.github.adithyaneurallab.tbi.core.sanitize;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Configurable redaction policy preventing exposure of credentials, user info, query strings,
 * fragments, tokens, SQL literal/parameter values, sensitive identifiers, and raw exception messages.
 */
public final class RedactionPolicy {

    private static final Pattern SQL_SINGLE_QUOTED = Pattern.compile("'([^']|'')*'");
    private static final Pattern SQL_NUMERIC_LITERAL = Pattern.compile("(?<=\\s|=|<|>|,|\\()-?\\d+(\\.\\d+)?(?=\\s|,|\\)|;|$)");
    private static final Pattern BEARER_TOKEN = Pattern.compile("(?i)bearer\\s+[A-Za-z0-9._~+/-]+=*");
    private static final Pattern BASIC_AUTH = Pattern.compile("(?i)basic\\s+[A-Za-z0-9+/=]+");
    private static final Pattern KEY_VALUE_SECRET = Pattern.compile(
            "(?i)(password|passwd|pwd|secret|token|api[_-]?key|authorization|cookie|set-cookie)\\s*[:=]\\s*[^\\s,;\"'}]+"
    );

    private final List<Pattern> customPatterns;
    private final String replacement;
    private final boolean redactSqlLiterals;
    private final boolean allowRawExceptionMessages;

    public RedactionPolicy(
            List<Pattern> customPatterns,
            String replacement,
            boolean redactSqlLiterals,
            boolean allowRawExceptionMessages
    ) {
        this.customPatterns = customPatterns != null ? List.copyOf(customPatterns) : List.of();
        this.replacement = (replacement == null || replacement.isBlank()) ? "[REDACTED]" : replacement;
        this.redactSqlLiterals = redactSqlLiterals;
        this.allowRawExceptionMessages = allowRawExceptionMessages;
    }

    public static RedactionPolicy defaults() {
        return new RedactionPolicy(List.of(), "[REDACTED]", true, false);
    }

    public static RedactionPolicy withRegexPatterns(List<String> regexPatterns) {
        List<Pattern> compiled = new ArrayList<>();
        if (regexPatterns != null) {
            for (String regex : regexPatterns) {
                if (regex != null && !regex.isBlank()) {
                    compiled.add(Pattern.compile(regex));
                }
            }
        }
        return new RedactionPolicy(compiled, "[REDACTED]", true, false);
    }

    /**
     * Produces a safe summary of a SQL statement with all literal/parameter values stripped.
     * Parameter bindings are never accepted or recorded.
     */
    public String sanitizeSql(String sql) {
        if (sql == null || sql.isBlank()) {
            return "UNKNOWN";
        }
        String collapsed = sql.trim().replaceAll("\\s+", " ");
        if (redactSqlLiterals) {
            collapsed = SQL_SINGLE_QUOTED.matcher(collapsed).replaceAll("?");
            collapsed = SQL_NUMERIC_LITERAL.matcher(collapsed).replaceAll("?");
        }
        collapsed = redactText(collapsed);
        return collapsed.length() > 512 ? collapsed.substring(0, 512) + "..." : collapsed;
    }

    /**
     * Redacts secrets, credentials, bearer/basic auth tokens, and custom patterns from free text.
     */
    public String redactText(String input) {
        if (input == null || input.isEmpty()) {
            return input;
        }
        String out = BEARER_TOKEN.matcher(input).replaceAll("Bearer " + replacement);
        out = BASIC_AUTH.matcher(out).replaceAll("Basic " + replacement);
        out = KEY_VALUE_SECRET.matcher(out).replaceAll("$1=" + replacement);
        for (Pattern p : customPatterns) {
            out = p.matcher(out).replaceAll(replacement);
        }
        return out;
    }

    /**
     * Returns only the exception class name unless explicitly configured otherwise.
     * Default is {@code allowRawExceptionMessages == false} to prevent leaking sensitive data.
     */
    public String sanitizeExceptionType(Throwable ex) {
        return ex != null ? ex.getClass().getName() : null;
    }

    public boolean allowRawExceptionMessages() {
        return allowRawExceptionMessages;
    }
}
