# Transaction Boundary Inspector (v1.1.0)

A production-grade, multi-module Maven library for **Java 17+**, **Spring Boot 3**, **Spring JDBC**, and **Spring-managed JPA transactions** that provides transaction boundary detection, lifecycle timelines, statistical anomaly detection, pluggable policy rules, SQL timing, async boundary tracking, and a lightweight observability dashboard.

> **Strict Evidence & Semantic Guarantees**
> - `TRANSACTION_ACTIVE` does **not** prove a JDBC connection is checked out. Spring JDBC/JPA often acquire connections lazily upon the first SQL statement or flush.
> - `CONNECTION_HELD` means a connection obtained through `InspectingDataSource` was checked out and not yet logically closed during the call.
> - `ASYNC_INHERITED` means an async task explicitly carried a parent transaction correlation ID across a thread boundary (thread-local propagation is **never** assumed).
> - `ASYNC_INDEPENDENT` means an async task ran on another thread without an active thread-local transaction.
> - `UNKNOWN` means transaction state could not be reliably verified (e.g., missing Reactor context) and is reported explicitly rather than silently treated as inactive.
> - Severity (`INFO`, `WARN`, `HIGH`, `CRITICAL`) and anomaly alerts communicate **risk or statistical deviation**, **never** confirmed connection pool exhaustion.

---

## Modules

| Module | Description |
| :--- | :--- |
| `tbi-core` | Framework-independent Java 17 core (zero Spring dependencies): `BoundaryInspector`, `TransactionTimelineEngine`, `AnomalyDetector` (Welford rolling baselines), `RuleEngine`, `RedactionPolicy`, `AlertNotifier` SPI, `AsyncEventDispatcher`, `ConnectionHoldTracker`, `CallDeduplicationGuard`, `UrlSanitizer`, and `StructuredJsonLogger`. |
| `tbi-jdbc` | Optional `InspectingDataSource` (checkout, acquisition latency, logical close, redacted SQL execution timing), `SpringTransactionContextProvider` (lifecycle & synchronization callbacks), `DataSourceBeanPostProcessor`, `HikariPoolMetricsProvider` (`Provenance.CONTEXTUAL`), and `TransactionBoundaryExecutor` (`ExecutorService`, `CompletableFuture`, `@Async`). |
| `tbi-spring-http` | `ClientHttpRequestInterceptor` for Spring `RestClient` and `RestTemplate`. |
| `tbi-webclient` | Optional reactive `WebClient` `ExchangeFilterFunction` using Reactor `Context` and Spring reactive transaction APIs. |
| `tbi-jdk-httpclient` | Optional wrapper for Java 11+ `java.net.http.HttpClient` (`send` and `sendAsync`). |
| `tbi-okhttp` | Optional OkHttp `Interceptor` (`TransactionBoundaryOkHttpInterceptor`). |
| `tbi-httpclient5` | Optional Apache HttpClient 5 `ExecChainHandler` (`TransactionBoundaryExecChainHandler`). |
| `tbi-openfeign` | Optional OpenFeign `Client` decorator (`InspectingFeignClient`). |
| `tbi-micrometer` | Optional Micrometer counters and timers with strictly bounded, low-cardinality tags. |
| `tbi-opentelemetry` | Optional read-only OpenTelemetry enrichment (`traceId`, `spanId`, `serviceName`) without creating duplicate spans. |
| `tbi-actuator` | Optional Spring Boot Actuator endpoint (`/actuator/tbi-timelines`), `SpringApplicationEventAlertNotifier`, and lightweight HTML dashboard (`/tbi/dashboard`). |
| `tbi-spring-boot-starter` | Spring Boot 3 auto-configuration starter (`AutoConfiguration.imports`) with `tbi.*` properties. |
| `tbi-demo` | Runnable Spring Boot 3 demo comparing outbound HTTP calls outside a transaction, inside a lazy transaction, and inside a transaction holding a JDBC connection (with `/tbi/dashboard`). |

---

## Installation

Add the starter from **Maven Central** (`io.github.adithyaneurallab`):

```xml
<dependencies>
    <dependency>
        <groupId>io.github.adithyaneurallab</groupId>
        <artifactId>tbi-spring-boot-starter</artifactId>
        <version>1.1.0</version>
    </dependency>
    <!-- Optional integrations -->
    <dependency>
        <groupId>io.github.adithyaneurallab</groupId>
        <artifactId>tbi-micrometer</artifactId>
        <version>1.1.0</version>
    </dependency>
    <dependency>
        <groupId>io.github.adithyaneurallab</groupId>
        <artifactId>tbi-opentelemetry</artifactId>
        <version>1.1.0</version>
    </dependency>
    <dependency>
        <groupId>io.github.adithyaneurallab</groupId>
        <artifactId>tbi-actuator</artifactId>
        <version>1.1.0</version>
    </dependency>
    <dependency>
        <groupId>io.github.adithyaneurallab</groupId>
        <artifactId>tbi-webclient</artifactId>
        <version>1.1.0</version>
    </dependency>
    <dependency>
        <groupId>io.github.adithyaneurallab</groupId>
        <artifactId>tbi-jdk-httpclient</artifactId>
        <version>1.1.0</version>
    </dependency>
    <dependency>
        <groupId>io.github.adithyaneurallab</groupId>
        <artifactId>tbi-okhttp</artifactId>
        <version>1.1.0</version>
    </dependency>
    <dependency>
        <groupId>io.github.adithyaneurallab</groupId>
        <artifactId>tbi-httpclient5</artifactId>
        <version>1.1.0</version>
    </dependency>
    <dependency>
        <groupId>io.github.adithyaneurallab</groupId>
        <artifactId>tbi-openfeign</artifactId>
        <version>1.1.0</version>
    </dependency>
</dependencies>
```

---

## Configuration Reference (`application.yml`)

```yaml
tbi:
  enabled: true
  enabled-clients:
    - REST_CLIENT
    - REST_TEMPLATE
    - WEB_CLIENT
    - OPEN_FEIGN
    - APACHE_HTTPCLIENT5
    - OKHTTP
    - JDK_HTTPCLIENT
  application-packages:
    - com.example.orders
  excluded-destinations:
    - /actuator
  connection-held-threshold: 200ms
  max-stack-depth: 8
  sampling-rate: 1.0
  emit-inactive-calls: false
  strict-mode: false
  strict-mode-block-on-transaction-active: true
  strict-mode-block-on-connection-held: true
  strict-mode-block-on-unknown: false
  structured-json-logging: true
  wrap-data-sources: true
  sql-timing-enabled: true
  max-completed-timelines: 256
  max-events-per-timeline: 128
  slow-transaction-warn-threshold: 500ms
  slow-transaction-critical-threshold: 2s
  transaction-leak-threshold: 30s
  repeated-call-warn-threshold: 2
  n-plus-one-threshold: 4
  anomaly-min-samples: 30
  anomaly-z-score-threshold: 3.0
  redaction-patterns:
    - "SSN-\\d{3}-\\d{2}-\\d{4}"
  async-dispatch-enabled: false
  async-queue-capacity: 1024
```

---

## Actuator Endpoints & Dashboard

When `tbi-actuator` is on the classpath:
- **`GET /actuator/tbi-timelines`** — Active transactions, suspected leaks, and recent completed timelines with SQL/HTTP/connection/async events and diagnostic findings.
- **`GET /actuator/tbi-timelines/{correlationId}`** — Complete timeline for a single transaction.
- **`GET /tbi/dashboard`** — Lightweight zero-dependency HTML timeline visualizer.

---

## Security & Redaction Guarantees

- Credentials / userinfo (`user:pass@host`), query strings, fragments, HTTP headers, request/response bodies, and SQL parameter bindings are **never** recorded.
- `RedactionPolicy` strips SQL string/numeric literals, Bearer/Basic auth headers, key/value secrets, and custom regex patterns.
- Raw exception messages are suppressed by default — only the exception class name and classified `CallOutcome` are emitted.
- Listener, metric, tracing, alerting, and diagnostic failures are caught and isolated so application flow is never disrupted (except explicit strict-mode rejection prior to dispatch).

---

## Migration from v1.0.0 to v1.1.0

v1.1.0 is **fully backward compatible** with v1.0.0:
- Existing 6-argument `BoundaryInspector`, 2-argument `TraceContext`, and 6-argument `PoolMetricsSnapshot` constructors remain supported.
- All new integrations (`tbi-jdk-httpclient`, `tbi-okhttp`, `tbi-httpclient5`, `tbi-openfeign`, `tbi-opentelemetry`, `tbi-actuator`) are strictly optional modules.
- `tbi-core` remains zero-Spring and framework-independent.

---

## Verification & Build

```bash
# Requires JDK 17+ and Maven 3.8+
mvn clean verify

# Run the demo (exposes /tbi/dashboard and /actuator/tbi-timelines)
mvn -pl tbi-demo spring-boot:run

# Publish to Maven Central Portal (requires server id "central" in settings.xml + GPG key)
mvn deploy -Prelease -DskipTests
```

---

## License

MIT License — see [LICENSE](LICENSE) for details.
