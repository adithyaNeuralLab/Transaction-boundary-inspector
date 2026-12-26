package io.github.adithyaneurallab.tbi.core.model;

/**
 * Supported outbound HTTP client types.
 */
public enum ClientType {
    REST_CLIENT,
    REST_TEMPLATE,
    WEB_CLIENT,
    OPEN_FEIGN,
    APACHE_HTTPCLIENT5,
    OKHTTP,
    JDK_HTTPCLIENT,
    CUSTOM
}
