# Task 4: Validation, errors and correlation ID

[Back to delivery plan](../docs/08-delivery-plan.md)

## Goal

Strict server-side validation with zero vendor calls on bad input, one ProblemDetail shape for every error, and a correlation ID that follows the request end to end.

## Covers

API-02, API-03, API-04, API-05, API-06, API-08, API-09, API-10 · UI-09, UI-10, UI-11

## Instructions

1. **Request validation** (doc 03 §1): `loanAmount` required integer cents 0..99,999,999,999,999 — fractional (`100.5`), numeric strings, negatives and missing are rejected (API-02). `loanTermInMonths` required whole number 12..480; `36.5` rejected, never truncated (API-03). `riskBand` exact enum `LOW|MEDIUM|HIGH`; `0` and lowercase rejected (API-04). `applicationId` optional, 1..50 chars of `[A-Za-z0-9._-]`, never sent to the vendor (API-05). Unknown JSON fields rejected (`fail-on-unknown-properties`, API-06).
2. **Jackson strictness** (doc 02 §8, `application.yml`): `accept-float-as-int: false`, case-sensitive enums, `fail-on-numbers-for-enums: true` — coercion must never silently succeed (AC-10..AC-13 are wire-level tests over real HTTP bodies, not just unit calls).
3. **Error handler** (`GlobalExceptionHandler`, doc 03 §2): every failure is `application/problem+json` with stable `code` + `correlationId` (API-08): `VALIDATION_FAILED` (400, plus `errors: [{field, message}]` with all bean-validation field errors), `MALFORMED_REQUEST` (400, unparseable JSON), 404 `NOT_FOUND`, 405 `METHOD_NOT_ALLOWED`, 415 `UNSUPPORTED_MEDIA_TYPE` (doc 03 §2), `INTERNAL_ERROR` (500) with stack trace logged server-side only (API-09: never stack traces, vendor text, host names or secrets in responses). Unreadable-body errors report the first Jackson field problem.
4. **Correlation ID filter** (doc 05 §3): read `X-Correlation-ID`; accept it only if it matches `^[A-Za-z0-9-]{8,64}$` (stops log injection), otherwise generate a UUID. Put it in MDC and on the response header (API-10), forward it to the vendor (VI-01), include it in every ProblemDetail and quote record, clear MDC at request end.
5. **Frontend validation** (doc 06): same rules client-side for fast feedback — amount (commas/spaces stripped, then `^\d{1,12}(\.\d{1,2})?$` dollars → cents), term 12..480 whole months, risk band required, applicationId pattern. On submit: validate first; if invalid, show the error next to the field, move focus to the first invalid field, and send **no request** (UI-10). Values are kept after success and failure (UI-09). Server field errors from a 400 are shown on the matching fields (doc 06 §4); other failures show the plain-language message plus `Reference: <correlationId>` when supplied (UI-11). Message mapping (doc 06 §5): `VENDOR_TIMEOUT`/`VENDOR_ERROR` → "The quote service did not respond. Please try again."; `VENDOR_UNAVAILABLE` → "The quote service is temporarily unavailable. Please try again in 30 seconds."; `VENDOR_AUTH_FAILED`/`VENDOR_REJECTED_REQUEST`/`INTERNAL_ERROR`/unknown/invalid-JSON → "Something went wrong. Please contact support."
6. **Tests**: wire-level MockMvc/integration cases for every AC-10..13 row asserting 400 **and zero vendor calls** (mock journal); handler unit tests for each code; filter tests for accept/reject/generate; frontend tests for each validation rule, focus behaviour and no-request-on-invalid (assert via the mock client/journal, not just the submit handler).

## Acceptance criteria

### Invalid input (400, `VALIDATION_FAILED`, vendor not called)

| # | Input |
|---|---|
| AC-10 | Amount negative (-1 cent), missing, fractional (`100.5` cents), or a numeric string |
| AC-11 | Term `11`, `481`, `36.5` or missing |
| AC-12 | Risk band `medium`, `EXTREME`, `0` or missing |
| AC-13 | Unknown field `loanAmnt` |

Text that is not valid JSON returns 400 `MALFORMED_REQUEST`.

| # | Given | Then |
|---|---|---|
| AC-22 | Request sent with `X-Correlation-ID: test-12345678` | The same ID appears in the response, the backend logs and the vendor request |

Done when AC-10 to AC-13 and AC-22 pass, with the vendor journal proving zero calls for invalid input.
