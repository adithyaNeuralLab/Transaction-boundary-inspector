package io.github.adithyaneurallab.tbi.core.model;

/**
 * Request metadata supplied by an HTTP client integration before dispatch.
 * Must never contain raw credentials, query strings, headers, or request bodies.
 */
public record HttpCallRequest(
        ClientType clientType,
        String method,
        String rawUri,
        String routeTemplate,
        String attemptId
) {
    public HttpCallRequest(ClientType clientType, String method, String rawUri, String routeTemplate) {
        this(clientType, method, rawUri, routeTemplate, null);
    }
}
