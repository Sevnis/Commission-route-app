# 02 Architecture

[Back to SPEC](../SPEC.md)

## 1. Principles

1. **Simple first.** Add a library or layer only when a requirement needs it.
2. **Swap at the edges.** The vendor and the record storage sit behind interfaces.
3. **The mock is a separate system.** It shares no code with the backend; only the contract connects them.
4. **Quality gates from the first commit.**

## 2. Components

| Container | Technology | Port on your machine | Role |
|---|---|---|---|
| `web` | nginx (unprivileged) serving the built React files | 3000 | Serves the page, forwards `/api/` to the backend, adds security headers |
| `backend` | Spring Boot | 8080 (API); 8081 management, not published | Validation, vendor calls, records |
| `vendor-mock` | WireMock + Java extension | 8089 | Simulated vendor |

All published ports bind to `127.0.0.1`. Because nginx forwards `/api/`, the browser sees one origin and no CORS setup is needed. In development, the Vite dev server forwards `/api` the same way.

## 3. Request flow

```mermaid
sequenceDiagram
    participant U as Browser
    participant B as Backend
    participant V as Vendor mock
    U->>B: POST /api/v1/quotes
    B->>B: assign correlation ID, validate
    loop up to 3 attempts, circuit breaker checked each time
        B->>V: POST /api/v1/commission-quotes (api-key)
        V-->>B: 200, 422 or failure
    end
    alt quote or limit response
        B->>B: build and record QuoteRecord
        B-->>U: 200 with outcome
    else failure
        B-->>U: ProblemDetail (502, 503 or 504)
    end
```

## 4. Repository layout

```
commission-quote/
├── backend/              Spring Boot application (Gradle subproject)
├── vendor-mock/          WireMock extension, mappings, Dockerfile (Gradle subproject)
├── frontend/             React application
├── spec/                 This specification (contracts/ holds the OpenAPI files)
├── config/checkstyle/    Shared Java style configuration
├── compose.yaml
├── settings.gradle.kts   Project structure
├── build.gradle.kts      Root build, shared quality rules
├── gradle/libs.versions.toml  Pinned dependency and plugin versions
├── gradlew               Gradle wrapper (see gradle/wrapper/)
├── .editorconfig
├── .env.example
└── README.md
```

## 5. Backend structure

Base package `com.example.commissionquote`.

| Package | Contents | May depend on |
|---|---|---|
| `domain` | `RiskBand`, `QuoteRequest`, `QuoteRecord`, `Outcome`, `VendorResult`, `VendorException`, interfaces `CommissionVendorPort` and `QuoteRecorder` | Java only |
| `application` | `QuoteService`: calls the vendor port, decides the outcome, records it | `domain` |
| `api` | Controller, request and response types, validation, error handler | `application`, `domain` |
| `vendor` | HTTP client, vendor request and response types, retry and circuit breaker | `domain` |
| `recording` | `LoggingQuoteRecorder` | `domain` |
| `config` | Clock/UUID beans and the correlation ID filter | any |

ArchUnit enforces:
- `domain` depends on no framework and no other package of ours.
- `api` does not use `vendor` or `recording`.
- Vendor types never appear outside `vendor`.
- No package cycles.
- No field injection, no `System.out`, no `double` or `float` fields in `domain`, `api` or `vendor`.

`application` may use Spring's `@Service` annotation and nothing else from Spring.

### Core types

```java
public enum RiskBand { LOW, MEDIUM, HIGH }

public enum Outcome { QUOTED, NO_COMMISSION, REFERRED_TO_SUPPORT }

public sealed interface VendorResult {
    record Quoted(String quoteId, BigDecimal commissionRate, long totalCommissionCents)
            implements VendorResult {}
    record AboveMaximum() implements VendorResult {}
}

public interface CommissionVendorPort {
    VendorResult requestQuote(QuoteRequest request, CallContext context);
}

public interface QuoteRecorder {
    void record(QuoteRecord record);
}
```

`CallContext` holds the correlation ID and record ID. Outcome rules in `QuoteService`:

| Vendor result | Outcome | Message |
|---|---|---|
| `Quoted` with a rate above zero | `QUOTED` | none |
| `Quoted` with rate and commission both zero | `NO_COMMISSION` | No commission payable |
| `AboveMaximum` | `REFERRED_TO_SUPPORT` | Please contact customer support |

Inject a `Clock` and an ID supplier so tests are deterministic.

### Vendor failures

The `vendor` package turns every failure, including an open circuit breaker, into a `VendorException` with one of these types. No other package sees HTTP or Resilience4j exceptions.

| Type | Cause | API response |
|---|---|---|
| `TIMEOUT` | Connect or response timeout | 504 `VENDOR_TIMEOUT` |
| `UNREACHABLE` | Connection refused or reset | 502 `VENDOR_ERROR` |
| `SERVER_ERROR` | Vendor 5xx | 502 `VENDOR_ERROR` |
| `INVALID_RESPONSE` | Unreadable or impossible response | 502 `VENDOR_ERROR` |
| `AUTH` | 401 or 403 | 502 `VENDOR_AUTH_FAILED` |
| `REJECTED` | Other 4xx | 502 `VENDOR_REJECTED_REQUEST` |
| `CIRCUIT_OPEN` | Breaker open | 503 `VENDOR_UNAVAILABLE` |

## 6. Quote record

The API response and the future database row have the same flat shape.

| Field | Type | Later column | In API response |
|---|---|---|---|
| `recordId` | UUID | `record_id uuid primary key` | yes |
| `createdAt` | UTC timestamp | `created_at timestamptz` | yes |
| `correlationId` | text | `correlation_id varchar(64)` | header only |
| `requestedBy` | text, empty until sign-in exists | `requested_by varchar(100) null` | no |
| `applicationId` | text, optional | `application_id varchar(50) null` | yes |
| `loanAmount` | integer cents | `loan_amount_cents bigint` | yes |
| `loanTermInMonths` | integer | `loan_term_months int` | yes |
| `riskBand` | enum | `risk_band varchar(6)` | yes |
| `currency` | `AUD` | `currency char(3)` | yes |
| `outcome` | enum | `outcome varchar(24)` | yes |
| `quoteId` | text, optional | `vendor_quote_id varchar(64) null` | yes |
| `commissionRate` | decimal, optional | `commission_rate numeric(7,6) null` | yes |
| `totalCommission` | integer cents | `total_commission_cents bigint null` | yes |

## 7. Backend configuration

| Property | Environment variable | Default |
|---|---|---|
| `vendor.base-url` | `VENDOR_BASE_URL` | none, required |
| `vendor.api-key` | `VENDOR_API_KEY` | none, required |
| `vendor.connect-timeout` | `VENDOR_CONNECTTIMEOUT` | `1s` |
| `vendor.read-timeout` | `VENDOR_READTIMEOUT` | `3s` |
| `vendor.retry.max-attempts` | `VENDOR_RETRY_MAXATTEMPTS` | `3` |
| `vendor.retry.initial-backoff` | `VENDOR_RETRY_INITIALBACKOFF` | `200ms` |
| `vendor.retry.multiplier` | `VENDOR_RETRY_MULTIPLIER` | `2.0` |
| `vendor.retry.jitter` | `VENDOR_RETRY_JITTER` | `0.5` |
| `vendor.circuit-breaker.window-size` | `VENDOR_CIRCUITBREAKER_WINDOWSIZE` | `20` |
| `vendor.circuit-breaker.minimum-calls` | `VENDOR_CIRCUITBREAKER_MINIMUMCALLS` | `20` |
| `vendor.circuit-breaker.failure-rate-threshold` | `VENDOR_CIRCUITBREAKER_FAILURERATETHRESHOLD` | `50` |
| `vendor.circuit-breaker.open-duration` | `VENDOR_CIRCUITBREAKER_OPENDURATION` | `30s` |
| `vendor.circuit-breaker.half-open-calls` | `VENDOR_CIRCUITBREAKER_HALFOPENCALLS` | `3` |

Bind these to a validated `@ConfigurationProperties` record so bad settings stop startup.

`.env.example` contains `VENDOR_API_KEY=local-dev-key-change-me`. The real `.env` is ignored by Git. Compose passes the same value to the backend and the mock.

## 8. Notes for the implementing agent

Spring Boot 4 differs from the Boot 3 code that is common in examples:
- Web starter is `spring-boot-starter-webmvc`; test starters are split per module.
- JSON is Jackson 3 (`tools.jackson` packages).
- Use `RestClient`, not `RestTemplate` (deprecated in 4.2).
- Tests run on JUnit 6, so use `archunit-junit6`.
- Set the JDK HTTP client to **HTTP/1.1**, which avoids protocol upgrade problems against plain-HTTP mocks.
- By default Jackson may accept `36.5` as `36`, or `0` as the first enum value. Configure it to reject both; AC-11 and AC-12 check this.
- Plain classes use Lombok (`@RequiredArgsConstructor`, `@Slf4j`); records stay Lombok-free.

## 9. Extension points

| Future need | What changes |
|---|---|
| Real vendor | `VENDOR_BASE_URL`, `VENDOR_API_KEY`; rerun contract tests; adjust only the `vendor` package if their behaviour differs |
| Save quotes | New `QuoteRecorder` using Spring Data and Flyway migrations; add `GET /api/v1/quotes/{recordId}` |
| Audit failed requests | Extend `QuoteService` to record failures |
| Staff sign-in | Spring Security as an OAuth2 resource server; single sign-on in the front end; fill `requestedBy` |
| Secrets management | Supply the same environment variables from a secrets vault |
| Cloud deployment | Images are already stateless; add deployment manifests. The circuit breaker state is per instance |
| API changes | Add `/api/v2`; do not break `v1` |
