# Transaction Boundary Inspector

A production-ready, multi-module Maven library for **Java 17+**, **Spring Boot 3**, **Spring JDBC**, and **Spring-managed JPA transactions** that detects outbound HTTP calls initiated while a database transaction is active — and identifies cases where a JDBC connection is demonstrably held during the remote call.

> **Important Distinctions**
> - `TRANSACTION_ACTIVE` does **not** prove a JDBC connection is checked out. Spring JDBC/JPA often acquire connections lazily on the first SQL statement or flush.
> - `CONNECTION_HELD` means a connection checked out through the optional `InspectingDataSource` wrapper was not yet logically closed during the call.
> - `UNKNOWN` means transaction state could not be reliably verified (for example, missing Reactor context) and is reported explicitly rather than silently treated as inactive.
> - Severity (`INFO`, `WARN`, `HIGH`) communicates **risk**, not proof of connection pool exhaustion.

---

## Modules

| Module | Description |
| :--- | :--- |
| `tbi-core` | Framework-independent Java 17 detection core, model, sanitization, connection-hold tracker, deduplication guard, policy engine, and structured JSON logger (zero Spring dependencies). |
| `tbi-jdbc` | Optional `InspectingDataSource` wrapper, `SpringTransactionContextProvider` (`TransactionSynchronizationManager`), `DataSourceBeanPostProcessor`, and optional `HikariPoolMetricsProvider`. |
| `tbi-spring-http` | `ClientHttpRequestInterceptor` for Spring `RestClient` and `RestTemplate`. |
| `tbi-webclient` | Optional reactive `WebClient` `ExchangeFilterFunction` using Reactor `Context` and Spring reactive transaction APIs. |
| `tbi-micrometer` | Optional Micrometer counters and timers with strictly bounded, low-cardinality tags. |
| `tbi-spring-boot-starter` | Spring Boot 3 auto-configuration starter (`AutoConfiguration.imports`) with `tbi.*` properties. |
| `tbi-demo` | Runnable Spring Boot 3 demo comparing outbound HTTP calls outside a transaction, inside a lazy transaction, and inside a transaction holding a JDBC connection. |

---

## Installation

Add the starter from **GitHub Packages**:

```xml
<repositories>
    <repository>
        <id>github</id>
        <url>https://maven.pkg.github.com/adithyaNeuralLab/Transaction-boundary-inspector</url>
    </repository>
</repositories>

<dependencies>
    <dependency>
        <groupId>io.github.adithyaneurallab</groupId>
        <artifactId>tbi-spring-boot-starter</artifactId>
        <version>1.0.0</version>
    </dependency>
    <!-- Optional: Micrometer metrics -->
    <dependency>
        <groupId>io.github.adithyaneurallab</groupId>
        <artifactId>tbi-micrometer</artifactId>
        <version>1.0.0</version>
    </dependency>
    <!-- Optional: Reactive WebClient integration -->
    <dependency>
        <groupId>io.github.adithyaneurallab</groupId>
        <artifactId>tbi-webclient</artifactId>
        <version>1.0.0</version>
    </dependency>
</dependencies>
```

---

## Configuration Example (`application.yml`)

```yaml
tbi:
  enabled: true
  enabled-clients:
    - REST_CLIENT
    - REST_TEMPLATE
    - WEB_CLIENT
  application-packages:
    - com.example.orders
  excluded-destinations:
    - /actuator
    - internal-health.local
  connection-held-threshold: 200ms
  max-stack-depth: 8
  sampling-rate: 1.0
  emit-inactive-calls: false
  strict-mode: false              # Observation-only by default; enable in tests only
  strict-mode-block-on-transaction-active: true
  strict-mode-block-on-connection-held: true
  strict-mode-block-on-unknown: false
  structured-json-logging: true
  wrap-data-sources: true
```

---

## Example Report (Structured JSON)

### 1. Outbound HTTP call while a JDBC connection is demonstrably held (`CONNECTION_HELD` / `HIGH`)

```json
{
  "eventId": "f4c0c2f0-9a14-4d8e-8d2f-1c4f9b7e2101",
  "callId": "b8c4e5f1-21aa-48d9-9b44-7e01f2c9a321",
  "phase": "COMPLETION",
  "timestamp": "2026-12-26T04:10:00.123Z",
  "httpMethod": "GET",
  "destinationHost": "127.0.0.1:8080",
  "routeTemplate": "/stub/payments/{id}",
  "clientType": "REST_CLIENT",
  "evidenceLevel": "CONNECTION_HELD",
  "severity": "HIGH",
  "outcome": "SUCCESS",
  "httpStatusCode": 200,
  "httpDurationMs": 62.418,
  "strictModeBlocked": false,
  "transaction": {
    "state": "ACTIVE",
    "name": "io.github.adithyaneurallab.tbi.demo.OrderService.callInsideTransactionHoldingConnection",
    "readOnly": false,
    "correlationId": "c1f8a2d4-3b91-49a7-83e2-29b9f0180011"
  },
  "dataSourceAlias": "dataSource",
  "connectionHold": {
    "dataSourceAlias": "dataSource",
    "connectionId": "dataSource#conn-2",
    "elapsedHoldMsAtDispatch": 4.112,
    "finalHoldMsAfterRelease": null,
    "overlapMs": 62.418,
    "stillHeldAtCompletion": true
  },
  "stackTrace": [
    {
      "class": "io.github.adithyaneurallab.tbi.demo.OrderService",
      "method": "callInsideTransactionHoldingConnection",
      "file": "OrderService.java",
      "line": 42
    }
  ],
  "recommendation": "Move this remote HTTP call outside the database transaction boundary where consistency requirements permit; a JDBC connection was demonstrably held during remote I/O, increasing connection hold duration and pool contention risk."
}
```

### 2. Lazy active transaction (`TRANSACTION_ACTIVE` / `WARN`)

```json
{
  "phase": "START",
  "httpMethod": "GET",
  "destinationHost": "127.0.0.1:8080",
  "routeTemplate": "/stub/payments/{id}",
  "clientType": "REST_CLIENT",
  "evidenceLevel": "TRANSACTION_ACTIVE",
  "severity": "WARN",
  "outcome": "UNKNOWN",
  "transaction": {
    "state": "ACTIVE",
    "name": "io.github.adithyaneurallab.tbi.demo.OrderService.callInsideLazyTransaction",
    "readOnly": false
  },
  "recommendation": "An active database transaction was open during this outbound HTTP call. Although no JDBC connection checkout was confirmed, move remote I/O outside the @Transactional method (e.g., programmatic TransactionTemplate or after-commit callback) where consistency requirements permit."
}
```

---

## Security & Redaction

- Credentials / userinfo (`user:pass@host`), query strings (`?token=...`), fragments (`#...`), headers, and request/response bodies are **never** logged.
- Dynamic path segments (UUIDs, numeric IDs, emails, and long alphanumeric tokens) are automatically masked when a route template is unavailable.
- Raw exception messages are never logged — only the exception class name and classified `CallOutcome`.
- Reporting failures inside any `BoundaryEventListener` are caught and suppressed so application behavior is never altered (except intentional strict-mode rejection before dispatch).

---

## Overhead & Limitations

- **Overhead:** Single `System.nanoTime()` read and `TransactionSynchronizationManager` lookup per outbound HTTP call; stack trace capture uses Java's lazy `StackWalker` bounded to `tbi.max-stack-depth`. No connections are ever acquired for inspection.
- **Limitations:**
  - Unwrapped `DataSource` instances cannot prove `CONNECTION_HELD` and report `TRANSACTION_ACTIVE` instead.
  - Reactive flows require Reactor `Context` propagation; without a `TransactionContext` in context, state is reported as `UNKNOWN`.
  - Micrometer labels are strictly bounded (`client`, `evidence`, `severity`, `outcome`, `method`, `ds_alias`) to prevent cardinality explosions.
  - Pool metrics (`HikariPoolMetricsProvider`) are purely contextual and do not prove causation.

---

## Verification Steps

```bash
# Requires JDK 17+ and Maven 3.8+
mvn clean verify

# Run the demo comparing outside vs inside transaction
mvn -pl tbi-demo spring-boot:run

# Publish to GitHub Packages (requires settings.xml with server id "github")
mvn deploy -Prelease -DskipTests
```

---

## License

Apache License 2.0
