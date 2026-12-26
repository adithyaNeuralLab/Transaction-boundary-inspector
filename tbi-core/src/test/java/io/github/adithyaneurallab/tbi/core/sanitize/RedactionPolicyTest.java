package io.github.adithyaneurallab.tbi.core.sanitize;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class RedactionPolicyTest {

    @Test
    void stripsSqlLiteralsTokensAndCustomPatterns() {
        RedactionPolicy policy = RedactionPolicy.withRegexPatterns(List.of("SSN-\\d{3}-\\d{2}-\\d{4}"));
        String sanitized = policy.sanitizeSql(
                "SELECT * FROM users WHERE email = 'alice@example.com' AND pin = 12345 AND note = 'SSN-123-45-6789'"
        );
        assertThat(sanitized).doesNotContain("alice@example.com");
        assertThat(sanitized).doesNotContain("12345");
        assertThat(sanitized).doesNotContain("123-45-6789");
        assertThat(sanitized).contains("?");

        String text = policy.redactText("Authorization: Bearer eyJhbGciOiJIUzI1NiJ9.abc.def password=supersecret SSN-999-88-7777");
        assertThat(text).doesNotContain("eyJhbGciOiJIUzI1NiJ9");
        assertThat(text).doesNotContain("supersecret");
        assertThat(text).doesNotContain("999-88-7777");
    }
}
