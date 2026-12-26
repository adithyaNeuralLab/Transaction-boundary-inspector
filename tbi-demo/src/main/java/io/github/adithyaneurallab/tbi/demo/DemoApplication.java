package io.github.adithyaneurallab.tbi.demo;

import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestTemplate;

@SpringBootApplication
public class DemoApplication {

    public static void main(String[] args) {
        SpringApplication.run(DemoApplication.class, args);
    }

    @Bean
    public RestTemplate restTemplate(RestTemplateBuilder builder) {
        return builder.build();
    }

    @Bean
    public RestClient restClient(RestClient.Builder builder) {
        return builder.build();
    }

    @Bean
    public CommandLineRunner initSchema(JdbcTemplate jdbcTemplate) {
        return args -> {
            jdbcTemplate.execute(
                    "CREATE TABLE IF NOT EXISTS orders (id VARCHAR(64) PRIMARY KEY, status VARCHAR(32) NOT NULL)"
            );
        };
    }

    @Bean
    public CommandLineRunner runComparison(
            OrderService orderService,
            Environment env
    ) {
        return args -> {
            String port = env.getProperty("local.server.port", "8080");
            String baseUrl = "http://127.0.0.1:" + port;
            boolean autoRun = Boolean.parseBoolean(env.getProperty("demo.auto-run", "true"));
            if (!autoRun) {
                return;
            }
            System.out.println("=== Demo 1: Remote HTTP call OUTSIDE transaction (INACTIVE / INFO) ===");
            orderService.callOutsideTransaction(baseUrl + "/stub/payments/12345");

            System.out.println("=== Demo 2: Remote HTTP call INSIDE @Transactional BEFORE SQL (TRANSACTION_ACTIVE / WARN) ===");
            orderService.callInsideLazyTransaction(baseUrl + "/stub/payments/12345");

            System.out.println("=== Demo 3: Remote HTTP call INSIDE @Transactional AFTER SQL (CONNECTION_HELD / WARN or HIGH) ===");
            orderService.callInsideTransactionHoldingConnection("ord-1", baseUrl + "/stub/payments/12345");
        };
    }
}
