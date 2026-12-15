# Commission Quote Application: Specification

Version 1.0 · 13 December 2026 · Status: ready for review

## 1. Executive summary

Lending staff need to generate **commission quotes** from loan details. The quote comes from a third-party vendor API that is not yet available, although its request and response fields and its use of an API key are agreed.

This specification describes a small web application that staff can use now, together with a mock of the vendor API, so development is not blocked. It is an MVP built to be extended: few moving parts, with enterprise practices in place from the first commit.

| Part | What it is |
|---|---|
| Web app | One React page: enter loan details, press **Generate Quote**, see the result |
| Backend | Java Spring Boot service that validates input, calls the vendor with the API key, and handles failures |
| Vendor mock | Dockerised WireMock with a small Java extension that checks the key, calculates commission and fails at random |

Moving to the real vendor should need only a new URL and key, **if** the real API behaves like the mock. The mock's paths, error format and limit responses are our assumptions, listed in [section 9](#9-confirm-before-or-during-the-build).

## 2. Scope

**In scope**
- Quote form, result display, loading and error states
- Backend API, vendor integration with timeouts, retries and a circuit breaker
- Vendor mock with API key security and simulated failures
- Logging, correlation IDs, health checks
- Automated tests and code checks (run locally; no CI pipeline in the POC)
- Local run with Docker Compose

**Out of scope for the MVP** (each has a planned place to be added, see [architecture](docs/02-architecture.md#9-extension-points))
- Staff sign-in and roles
- Saving quotes or showing quote history
- Cloud deployment
- Currencies other than AUD, other languages
- Changes to any existing Lending Platform system

## 3. Definitions

| Term | Meaning |
|---|---|
| Staff user | Lending Platform employee generating a quote, on the internal network |
| Loan application | The loan the quote relates to; identified by an optional `applicationId` |
| Commission quote | The vendor's answer: `quoteId`, `commissionRate`, `totalCommission` |
| Commission rate | Decimal fraction: `0.015` means 1.5% |
| Risk band | `LOW`, `MEDIUM` or `HIGH` |
| Outcome | How a request ended: `QUOTED`, `NO_COMMISSION` or `REFERRED_TO_SUPPORT` |
| Quote record | Our record of one successful request and its outcome. Logged now, stored in a database later |
| Vendor | The third party that owns the Commission Quote API |
| Vendor mock | Our stand-in for the vendor, used for development and testing only |
| Correlation ID | ID that follows one request through every log, header `X-Correlation-ID` |
| ProblemDetail | Standard error body ([RFC 9457](https://www.rfc-editor.org/rfc/rfc9457)) |
| Circuit breaker | Stops calling a failing vendor for a while, then tests whether it has recovered |

## 4. How it works

```
 Browser                 Backend                        Vendor mock
 (React)                 (Spring Boot)                  (WireMock + extension)
    |                        |                                |
    |  POST /api/v1/quotes   |                                |
    |----------------------->|  validate input                |
    |                        |  POST /api/v1/commission-quotes|
    |                        |  header: api-key               |
    |                        |------------------------------->| check key
    |                        |                                | maybe fail
    |                        |   quote, limit response        | calculate
    |                        |<---------- or error -----------|
    |                        |  retry / circuit breaker       |
    |   result or            |  log quote record              |
    |<--ProblemDetail--------|                                |
```

The browser never calls the vendor, so the API key stays on the server.

## 5. Business rules

| Rule | Value | Applied by |
|---|---|---|
| Loan amount | Required, not negative | Backend |
| Loan term | 12 to 480 whole months (1 to 40 years) | Backend |
| Risk band | Required: `LOW`, `MEDIUM`, `HIGH` | Backend |
| Amount below $200 | No commission | Vendor |
| Amount above $20,000,000 | "Please contact customer support" | Vendor |
| Base rate | LOW 1.00%, MEDIUM 1.50%, HIGH 2.00% | Vendor mock |
| Term over 60 months | Rate + 0.25 percentage points | Vendor mock |
| Commission | amount × rate, rounded half-up to cents | Vendor mock |

$200 and $20,000,000 both receive a normal quote. The rates are placeholders for the mock, not real commercial terms.

## 6. Key decisions

| Area | Decision |
|---|---|
| Front end | React, TypeScript, Vite. No UI or state libraries |
| Back end | Java 25, Spring Boot 4.2, Gradle (Kotlin DSL) |
| Errors | `application/problem+json` from both APIs |
| Resilience | 3 s per attempt, 2 retries with exponential backoff and jitter, circuit breaker |
| Failures in the mock | 20% of valid requests by default, configurable |
| Data | Nothing saved; record shape is ready for a database |
| Security | API key from environment variables; no user sign-in yet |

The full log with reasons is in [decisions](docs/09-decisions.md).

## 7. Quality bar

A change is merged only when all of these pass:

- Java: Checkstyle, SpotBugs, ArchUnit
- React: ESLint, Prettier, TypeScript strict type check
- At least **99% line and branch coverage**, separately for backend, front end and mock extension
- Integration tests against the dockerised mock (AC-01 to AC-22)
- (POC scope decisions, Dec 2026: mutation testing, browser end-to-end tests and automated accessibility checks are not included — behaviour is covered by component tests, the dockerised contract suite and a manual keyboard/screen-reader check. Secret, dependency and container scans are not wired; secret hygiene is by env-only configuration and review.)

## 8. Document map

| Document | Read it for |
|---|---|
| [01 Requirements](docs/01-requirements.md) | What it must do, with acceptance criteria |
| [02 Architecture](docs/02-architecture.md) | Components, code structure, configuration, extension points |
| [03 API contracts](docs/03-api-contracts.md) | Both APIs, examples, error codes |
| [04 Vendor mock](docs/04-vendor-mock.md) | WireMock extension, failure simulation, Docker image |
| [05 Resilience, observability, security](docs/05-resilience-observability-security.md) | Timeouts, retries, circuit breaker, logs, secrets |
| [06 Front end](docs/06-frontend.md) | Screen layout, states, messages |
| [07 Quality and testing](docs/07-quality-and-testing.md) | Test layers, code checks, local gates |
| [08 Delivery plan](docs/08-delivery-plan.md) | Ordered build tasks |
| [09 Decisions](docs/09-decisions.md) | Decision log, versions, risks, open questions |
| [Quote API (OpenAPI)](contracts/quote-api.openapi.yaml) | Our backend API |
| [Vendor API (OpenAPI)](contracts/vendor-commission-api.openapi.yaml) | The vendor API as mocked |

**For a coding agent:** read this file, then 01, 02 and 03, then work through 08 in order. Where documents disagree, the OpenAPI files win for API shape and 01 wins for behaviour.

## 9. Confirm before or during the build

These are choices made while writing this specification, not things the brief stated.

1. **Zero amount is accepted** and returns "No commission", because the backend only rejects negative amounts.
2. **Technical input limits:** at most 2 decimal places and 12 whole-number digits in the browser's dollar input (the API carries integer cents). This is not a business limit.
3. **Above $20m** the mock replies with HTTP 422, so the agreed success response stays unchanged. Below $200 it returns a normal quote with zero commission.
4. **Retries can create duplicate quotes** at the real vendor. We send an `Idempotency-Key`; ask the vendor whether they honour it.
5. **GST:** ask the vendor whether commission amounts include it.
6. **Java versions** must include the November 2026 fix for CVE-2026-114938. See [risks](docs/09-decisions.md#3-risks).
