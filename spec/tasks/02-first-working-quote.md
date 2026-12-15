# Task 2: First working quote, end to end

[Back to delivery plan](../docs/08-delivery-plan.md)

## Goal

One slice through the whole system: form → backend validation → vendor call with API key → calculated commission → result display, for the plain happy path.

## Covers

UI-01, UI-02, UI-03, UI-05 · API-01, API-12 · VI-01, VI-02 · VM-01, VM-02, VM-03, VM-07 · NFR-01, NFR-05

## Instructions

1. **Domain types first** (doc 02 §5): records `QuoteRequest`/`QuoteRecord`/`CallContext`, sealed `VendorResult` (`Quoted` carries `quoteId`, `BigDecimal commissionRate`, `long totalCommissionCents`; `AboveMaximum` marker), `Outcome` and `RiskBand` enums, `VendorException` with `FailureType`, and the `CommissionVendorPort` + `QuoteRecorder` interfaces. Money is integer cents everywhere on the wire (API-12); rates are `BigDecimal` fractions. Records stay Lombok-free; plain classes use Lombok `@RequiredArgsConstructor`/`@Slf4j` (doc 02 §8).
2. **Vendor mock calculation** (doc 04 §3): `CommissionCalculator` (pure, BigDecimal only): base rates LOW 0.0100 / MEDIUM 0.0150 / HIGH 0.0200, +0.0025 when term > 60, commission = amount × rate rounded `HALF_UP` to whole cents. `ApiKeyPolicy` constant-time compares the `api-key` header (checked before anything else — VM-02). `QuoteRequestParser` reads the body. `CommissionQuoteTransformer` runs the fixed order: api-key → body → calculate (chaos/limits arrive in Tasks 3/5), returns `{"quoteId":"Q-<uuid>",...}`. Delay/chaos wiring is Task 5; this task responds immediately.
3. **Backend vendor client**: `RestClient` on the JDK `HttpClient` forced to HTTP/1.1 (doc 02 §8), base URL + `api-key` + `X-Correlation-ID` + `Idempotency-Key` headers on every call (VI-01). Parse the vendor response strictly (Jackson 3 `tools.jackson`): missing `quoteId`/rate/commission → `INVALID_RESPONSE`. Every failure becomes a domain `VendorException`; HTTP/resilience exceptions never escape the `vendor` package.
4. **QuoteService**: build `CallContext` (correlation ID from MDC, `recordId` from the injected `Supplier<UUID>` — the same value is the Idempotency-Key), call the port, map `Quoted` → `QUOTED` (both-zero rate+commission is Task 3), build the `QuoteRecord`, write it through `QuoteRecorder` **before** returning, return the record (API-11, API-13).
5. **API layer**: `POST /api/v1/quotes` controller (doc 03 §1); request record with Bean Validation (amount required integer 0..99,999,999,999,999 cents, term 12..480, riskBand enum, optional `applicationId` pattern — full validation table in Task 4); `QuoteResponse.from(record)`.
6. **Frontend**: the single page (doc 06): labelled fields (Application ID optional, Loan amount, Loan term, Risk band drop-down with no default — UI-02), **Generate Quote** button (Enter submits — UI-03), dollars→cents conversion in `format.ts` (integer arithmetic only), `quoteClient.ts` POSTs same-origin `/api/v1/quotes`, `QuoteResult` shows quote ID, rate as percent, total commission in AUD and the inputs returned by the server (UI-05). The term field carries the hint "12 to 480 months (1 to 40 years)" (doc 06 §1).
7. **Compose**: web (nginx serving the built app, `/api/` proxy, security headers, 16k body limit), backend (8080, healthcheck on 8081 liveness), vendor-mock (8089) — doc 02 §2, doc 05 §6. One command starts everything (NFR-01).

## Acceptance criteria

Amounts are dollars; on the wire they are integer cents (dollars × 100).

| # | Amount | Term | Band | Expected |
|---|---|---|---|---|
| AC-01 | 10,000 | 36 | MEDIUM | `QUOTED`, rate 0.015, commission 150.00 |
| AC-02 | 250,000 | 60 | LOW | `QUOTED`, rate 0.01, commission 2,500.00 |
| AC-03 | 250,000 | 61 | LOW | `QUOTED`, rate 0.0125, commission 3,125.00 |
| AC-04 | 201 | 12 | MEDIUM | `QUOTED`, commission **3.02** (proves half-up decimal maths; floating point gives 3.01) |
| AC-05 | 200 | 12 | LOW | `QUOTED`, commission 2.00 |
| AC-08 | 20,000,000 | 480 | HIGH | `QUOTED`, rate 0.0225, commission 450,000.00 |
| AC-14 | Mock called with no key or a wrong key | | | 401, `INVALID_API_KEY` |

Done when the ACs above pass and a person can get a quote in the browser via `docker compose up --build`.
