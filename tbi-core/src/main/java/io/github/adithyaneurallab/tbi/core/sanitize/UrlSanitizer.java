package io.github.adithyaneurallab.tbi.core.sanitize;

import java.net.URI;
import java.util.regex.Pattern;

/**
 * Sanitizes outbound HTTP destinations to prevent leaking credentials, query strings,
 * fragments, tokens, or dynamic path identifiers.
 */
public final class UrlSanitizer {

    private static final Pattern UUID_SEGMENT = Pattern.compile(
            "^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$");
    private static final Pattern NUMERIC_SEGMENT = Pattern.compile("^\\d+$");
    private static final Pattern LONG_HEX_OR_TOKEN_SEGMENT = Pattern.compile("^[A-Za-z0-9_-]{16,}$");
    private static final Pattern EMAIL_SEGMENT = Pattern.compile("^[^@/\\s]+@[^@/\\s]+\\.[^@/\\s]+$");

    private UrlSanitizer() {
    }

    public record SanitizedDestination(String host, String routeTemplate) {
    }

    /**
     * Produces a redacted host and route template from a raw URI and optional known route template.
     */
    public static SanitizedDestination sanitize(String rawUri, String knownRouteTemplate) {
        String host = extractSanitizedHost(rawUri);
        String route;
        if (knownRouteTemplate != null && !knownRouteTemplate.isBlank()) {
            route = sanitizeTemplate(knownRouteTemplate);
        } else {
            route = sanitizePathFromUri(rawUri);
        }
        return new SanitizedDestination(host, route);
    }

    private static String extractSanitizedHost(String rawUri) {
        if (rawUri == null || rawUri.isBlank()) {
            return "unknown";
        }
        try {
            URI uri = URI.create(rawUri.trim());
            String host = uri.getHost();
            if (host == null || host.isBlank()) {
                return "unknown";
            }
            int port = uri.getPort();
            String lowerHost = host.toLowerCase();
            return port > 0 ? lowerHost + ":" + port : lowerHost;
        } catch (IllegalArgumentException ex) {
            // Strip any credentials/query/fragment even for malformed URIs
            return "unknown";
        }
    }

    private static String sanitizeTemplate(String template) {
        String cleaned = template.trim();
        // Strip scheme/authority if caller passed a full URI template
        int schemeIdx = cleaned.indexOf("://");
        if (schemeIdx >= 0) {
            int pathStart = cleaned.indexOf('/', schemeIdx + 3);
            cleaned = pathStart >= 0 ? cleaned.substring(pathStart) : "/";
        }
        cleaned = stripQueryAndFragment(cleaned);
        if (!cleaned.startsWith("/")) {
            cleaned = "/" + cleaned;
        }
        return cleaned;
    }

    private static String sanitizePathFromUri(String rawUri) {
        if (rawUri == null || rawUri.isBlank()) {
            return "/";
        }
        String path;
        try {
            URI uri = URI.create(rawUri.trim());
            path = uri.getRawPath();
        } catch (IllegalArgumentException ex) {
            path = stripQueryAndFragment(rawUri.trim());
            int schemeIdx = path.indexOf("://");
            if (schemeIdx >= 0) {
                int pathStart = path.indexOf('/', schemeIdx + 3);
                path = pathStart >= 0 ? path.substring(pathStart) : "/";
            }
        }
        if (path == null || path.isBlank()) {
            return "/";
        }
        path = stripQueryAndFragment(path);
        String[] segments = path.split("/");
        StringBuilder sb = new StringBuilder(path.length());
        for (String segment : segments) {
            if (segment.isEmpty()) {
                continue;
            }
            sb.append('/').append(maskSegment(segment));
        }
        return sb.length() == 0 ? "/" : sb.toString();
    }

    private static String stripQueryAndFragment(String input) {
        int q = input.indexOf('?');
        int f = input.indexOf('#');
        int cut = -1;
        if (q >= 0 && f >= 0) {
            cut = Math.min(q, f);
        } else if (q >= 0) {
            cut = q;
        } else if (f >= 0) {
            cut = f;
        }
        return cut >= 0 ? input.substring(0, cut) : input;
    }

    private static String maskSegment(String segment) {
        if (segment.startsWith("{") && segment.endsWith("}")) {
            return segment;
        }
        if (UUID_SEGMENT.matcher(segment).matches()) {
            return "{uuid}";
        }
        if (NUMERIC_SEGMENT.matcher(segment).matches()) {
            return "{id}";
        }
        if (EMAIL_SEGMENT.matcher(segment).matches()) {
            return "{email}";
        }
        if (LONG_HEX_OR_TOKEN_SEGMENT.matcher(segment).matches() && hasDigit(segment)) {
            return "{token}";
        }
        return segment;
    }

    private static boolean hasDigit(String s) {
        for (int i = 0; i < s.length(); i++) {
            if (Character.isDigit(s.charAt(i))) {
                return true;
            }
        }
        return false;
    }
}
