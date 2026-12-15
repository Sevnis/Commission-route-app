# 01 Requirements

[Back to SPEC](../SPEC.md)

"Must" is mandatory. Each requirement has an ID; tests reference the IDs in their names or tags.

## 1. Web application

| ID | Requirement |
|---|---|
| UI-01 | A form captures `loanAmount`, `loanTermInMonths`, `riskBand` and an optional `applicationId` |
| UI-02 | Risk band is a drop-down with no default selection |
| UI-03 | A **Generate Quote** button submits the form; pressing Enter does the same |
| UI-04 | While a request is running the button is disabled, reads "Generating…" and the loading state is announced to screen readers. A second submit is impossible |
| UI-05 | A `QUOTED` result shows quote ID, commission rate as a percentage, total commission in AUD, and the inputs used |
| UI-06 | `NO_COMMISSION` shows "No commission payable" and $0.00 |
| UI-07 | `REFERRED_TO_SUPPORT` shows only "Please contact customer support" and the inputs used; no rate or amount |
| UI-08 | A previous result or error is removed as soon as a new request starts |
| UI-09 | Form values are kept after success and after failure |
| UI-10 | Invalid input is shown next to the field, focus moves to the first invalid field and no request is sent |
| UI-11 | A failed request shows a plain-language message and, when the server supplied one, the correlation ID as a support reference |
| UI-12 | The browser gives up after 15 s and shows the "cannot reach the server" message |
| UI-13 | The form is usable by keyboard only and meets WCAG 2.2 AA |

## 2. Backend

| ID | Requirement |
|---|---|
| API-01 | `POST /api/v1/quotes` accepts the inputs and returns a quote record ([contract](03-api-contracts.md)) |
| API-02 | `loanAmount` is required, an integer number of cents from 0 to 99,999,999,999,999 (= $999,999,999,999.99). Fractional cents, numeric strings and negative values are rejected |
| API-03 | `loanTermInMonths` is a required whole number from 12 to 480. `36.5` is rejected, never truncated |
| API-04 | `riskBand` is a required enum: `LOW`, `MEDIUM`, `HIGH`. Numbers such as `0` are rejected |
| API-05 | `applicationId` is optional, 1 to 50 characters from `A-Z a-z 0-9 . _ -`. It is not sent to the vendor |
| API-06 | Unknown request fields are rejected |
| API-07 | The backend does **not** apply the $200 or $20,000,000 limits. Those belong to the vendor |
| API-08 | All errors are ProblemDetail bodies with a stable `code` and the `correlationId` |
| API-09 | Error responses never contain stack traces, vendor response text, internal host names or secrets |
| API-10 | Every response carries `X-Correlation-ID` |
| API-11 | Each successful request produces one quote record, written through the `QuoteRecorder` interface (MVP: a log entry) |
| API-12 | Money is integer cents on every wire (`loanAmount`, `totalCommission` carry cents, contrary to their dollar-sounding names — see README money-units note); rates are `BigDecimal` fractions, never `double` or `float`, and are written without scientific notation |
| API-13 | If recording a quote fails, the request fails with 500. A quote is never shown without being recorded |

## 3. Vendor integration

| ID | Requirement |
|---|---|
| VI-01 | Every vendor call sends `api-key`, `X-Correlation-ID` and `Idempotency-Key` |
| VI-02 | The application refuses to start if the API key or vendor URL is missing |
| VI-03 | Connect timeout 1 s, response timeout 3 s per attempt |
| VI-04 | Timeouts, connection errors and 500, 502, 503, 504 are retried up to 2 times with exponential backoff and jitter |
| VI-05 | 4xx responses are not retried |
| VI-06 | A circuit breaker stops calls after repeated failures and recovers automatically |
| VI-07 | A vendor response with missing or impossible values is treated as a vendor error |

## 4. Vendor mock

| ID | Requirement |
|---|---|
| VM-01 | Accepts `loanAmount`, `loanTermInMonths`, `riskBand` and returns `quoteId`, `commissionRate`, `totalCommission` |
| VM-02 | A request without a valid `api-key` header gets 401. This is checked before anything else |
| VM-03 | Calculates commission as in [the rules](04-vendor-mock.md#3-business-rules) |
| VM-04 | Below $200 (20,000 cents): zero rate and zero commission. Above $20,000,000 (2,000,000,000 cents): 422 with code `AMOUNT_ABOVE_MAXIMUM` |
| VM-05 | Fails a configurable share of valid requests (default 20%) with 500, 503 or a too-slow response |
| VM-06 | Adds a random delay of 100 to 800 ms to normal responses (configurable) |
| VM-07 | Runs as a Docker container based on WireMock |

## 5. Non-functional

| ID | Requirement |
|---|---|
| NFR-01 | One command (`docker compose up --build`) starts the whole system |
| NFR-02 | Logs (plain text) carry the correlation ID on every line written while handling a request; structured/ECS JSON deferred |
| NFR-03 | Liveness and readiness endpoints. A vendor outage does not make the backend "not ready" |
| NFR-04 | Deferred in the POC: no metrics endpoint is exposed (management port serves health/info only) |
| NFR-05 | No secrets in source control, images, browser code or logs |
| NFR-06 | Line and branch coverage of at least 99% per module |
| NFR-07 | Backend adds less than 100 ms to vendor time at the 95th percentile, on a developer machine |
| NFR-08 | Worst case answer to the browser is under 12 s |
| NFR-09 | Current Chrome and Edge are supported |
| NFR-10 | A new developer can run the system and tests by following the README |
| NFR-11 | With the `prod` profile, a vendor URL that is not HTTPS stops startup |

## 6. Acceptance criteria

The mock's random failures are switched off unless a row says otherwise. Amounts in the tables below are dollars; on the wire they are integer cents (dollars × 100 — AC-01 sends `loanAmount: 1000000`).

### Outcomes

| # | Amount | Term | Band | Expected |
|---|---|---|---|---|
| AC-01 | 10,000 | 36 | MEDIUM | `QUOTED`, rate 0.015, commission 150.00 |
| AC-02 | 250,000 | 60 | LOW | `QUOTED`, rate 0.01, commission 2,500.00 |
| AC-03 | 250,000 | 61 | LOW | `QUOTED`, rate 0.0125, commission 3,125.00 |
| AC-04 | 201 | 12 | MEDIUM | `QUOTED`, commission **3.02** (proves half-up decimal maths; floating point gives 3.01) |
| AC-05 | 200 | 12 | LOW | `QUOTED`, commission 2.00 |
| AC-06 | 199.99 | 12 | LOW | `NO_COMMISSION`, commission 0.00 |
| AC-07 | 0 | 12 | HIGH | `NO_COMMISSION` |
| AC-08 | 20,000,000 | 480 | HIGH | `QUOTED`, rate 0.0225, commission 450,000.00 |
| AC-09 | 20,000,000.01 | 480 | HIGH | `REFERRED_TO_SUPPORT`, no quote values |

### Invalid input (400, `VALIDATION_FAILED`, vendor not called)

| # | Input |
|---|---|
| AC-10 | Amount negative (-1 cent), missing, fractional (`100.5` cents), or a numeric string |
| AC-11 | Term `11`, `481`, `36.5` or missing |
| AC-12 | Risk band `medium`, `EXTREME`, `0` or missing |
| AC-13 | Unknown field `loanAmnt` |

Text that is not valid JSON returns 400 `MALFORMED_REQUEST`.

### Security and failures

| # | Given | Then |
|---|---|---|
| AC-14 | Mock called with no key or a wrong key | 401, `INVALID_API_KEY` |
| AC-15 | Backend configured with a wrong key | 502 `VENDOR_AUTH_FAILED`, exactly 1 vendor call, ERROR log without the key |
| AC-16 | Vendor fails twice, then succeeds | 200 to the user, 3 vendor calls |
| AC-17 | Vendor always returns 503 | 502 `VENDOR_ERROR` after 3 vendor calls |
| AC-18 | Vendor always too slow | 504 `VENDOR_TIMEOUT` after 3 attempts, in under 12 s |
| AC-19 | Vendor returns 400 | 502 `VENDOR_REJECTED_REQUEST`, 1 vendor call |
| AC-20 | Fresh start, vendor always 503, 7 requests | Requests 1 to 6 get 502; request 7 gets 503 `VENDOR_UNAVAILABLE` with `Retry-After`; the vendor received exactly 20 calls |
| AC-21 | Circuit open for 30 s, vendor healthy again | Trial calls succeed and the circuit closes |
| AC-22 | Request sent with `X-Correlation-ID: test-12345678` | The same ID appears in the response, the backend logs and the vendor request |
