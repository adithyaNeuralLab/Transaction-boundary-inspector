package io.github.adithyaneurallab.tbi.core.sanitize;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class UrlSanitizerTest {

    @Test
    void stripsCredentialsQueryFragmentAndDynamicIds() {
        var result = UrlSanitizer.sanitize(
                "https://user:pass@payments.example.com:8443/v1/orders/98765/items/550e8400-e29b-41d4-a716-446655440000?apiKey=secret#frag",
                null
        );
        assertThat(result.host()).isEqualTo("payments.example.com:8443");
        assertThat(result.routeTemplate()).isEqualTo("/v1/orders/{id}/items/{uuid}");
    }

    @Test
    void prefersKnownRouteTemplate() {
        var result = UrlSanitizer.sanitize(
                "https://api.example.com/users/alice-1234567890abcdef?debug=true",
                "/users/{userId}?ignored=1"
        );
        assertThat(result.host()).isEqualTo("api.example.com");
        assertThat(result.routeTemplate()).isEqualTo("/users/{userId}");
    }
}
