package io.github.adithyaneurallab.tbi.demo;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClient;

/**
 * Demonstrates outbound HTTP calls outside a transaction, inside a lazy transaction,
 * and inside a transaction with a demonstrably held JDBC connection.
 */
@Service
public class OrderService {

    private final JdbcTemplate jdbcTemplate;
    private final RestClient restClient;

    public OrderService(JdbcTemplate jdbcTemplate, RestClient restClient) {
        this.jdbcTemplate = jdbcTemplate;
        this.restClient = restClient;
    }

    public String callOutsideTransaction(String paymentUrl) {
        return restClient.get()
                .uri(paymentUrl)
                .retrieve()
                .body(String.class);
    }

    @Transactional
    public String callInsideLazyTransaction(String paymentUrl) {
        // No SQL executed yet — connection acquisition is typically lazy.
        return restClient.get()
                .uri(paymentUrl)
                .retrieve()
                .body(String.class);
    }

    @Transactional
    public String callInsideTransactionHoldingConnection(String orderId, String paymentUrl) {
        jdbcTemplate.update("MERGE INTO orders (id, status) VALUES (?, ?)", orderId, "PENDING");
        // JDBC connection is now checked out and held across the remote HTTP call!
        String response = restClient.get()
                .uri(paymentUrl)
                .retrieve()
                .body(String.class);
        jdbcTemplate.update("UPDATE orders SET status = ? WHERE id = ?", "CONFIRMED", orderId);
        return response;
    }
}
