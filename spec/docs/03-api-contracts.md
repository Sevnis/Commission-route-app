# 03 API contracts

[Back to SPEC](../SPEC.md)

The OpenAPI files are the source of truth: [quote API](../contracts/quote-api.openapi.yaml), [vendor API](../contracts/vendor-commission-api.openapi.yaml). This page explains them with examples.

Only the vendor's three request fields, three response fields and the `api-key` header were given. Paths, status codes and error bodies are our design.

## 1. Quote API (our backend)

`POST /api/v1/quotes`

| Header | Direction | Notes |
|---|---|---|
| `Content-Type: application/json` | request | required |
| `X-Correlation-ID` | both | Optional on request. Kept if it matches `^[A-Za-z0-9-]{8,64}$`, otherwise replaced with a new UUID |
| `Cache-Control: no-store` | response | |

Request:

```json
{
  "loanAmount": 25000000,
  "loanTermInMonths": 72,
  "riskBand": "LOW",
  "applicationId": "APP-10482"
}
```

Response 200, `QUOTED`:

```json
{
  "recordId": "7f3c2a9e-5d41-4b8a-9c1e-2a6f0d9b4e11",
  "createdAt": "2026-12-13T04:00:00Z",
  "outcome": "QUOTED",
  "message": null,
  "applicationId": "APP-10482",
  "loanAmount": 25000000,
  "loanTermInMonths": 72,
  "riskBand": "LOW",
  "currency": "AUD",
  "quoteId": "Q-0b9a6c1e-8f2d-4a57-b3c4-91d7e5a2f660",
  "commissionRate": 0.0125,
  "totalCommission": 312500
}
```

The other outcomes use the same shape:

| Outcome | `message` | `quoteId` | `commissionRate` | `totalCommission` |
|---|---|---|---|---|
| `NO_COMMISSION` | No commission payable | set | 0 | 0 |
| `REFERRED_TO_SUPPORT` | Please contact customer support | null | null | null |

Money note: `loanAmount` and `totalCommission` are integer cents on every wire in this document (both APIs), despite their dollar-sounding names — $250,000.00 is `25000000`. The UI converts between decimal dollars and cents.

These are business results, so they return 200, not an error.

## 2. Error format

```json
{
  "type": "https://lending.example.com/problems/validation-failed",
  "title": "Validation failed",
  "status": 400,
  "detail": "One or more fields are invalid.",
  "instance": "/api/v1/quotes",
  "code": "VALIDATION_FAILED",
  "correlationId": "3b1f6c0a-2d8e-4f7b-9a55-c4e0b7d81234",
  "errors": [
    { "field": "loanTermInMonths", "message": "must be between 12 and 480" }
  ]
}
```

Implement it with Spring's `ProblemDetail` and a `@RestControllerAdvice` that extends `ResponseEntityExceptionHandler`, adding `code`, `correlationId` and `errors` as properties.

Content type is `application/problem+json`. `code` is stable and is what the front end reads. `errors` appears only for validation failures. The `type` domain is a placeholder.

| Status | `code` | Cause |
|---|---|---|
| 400 | `VALIDATION_FAILED` | A field is missing, invalid or unknown |
| 400 | `MALFORMED_REQUEST` | Body is not readable JSON |
| 404 / 405 / 415 | `NOT_FOUND` / `METHOD_NOT_ALLOWED` / `UNSUPPORTED_MEDIA_TYPE` | Standard HTTP errors |
| 500 | `INTERNAL_ERROR` | Unexpected fault, including failure to record |
| 502 | `VENDOR_ERROR` | Vendor 5xx, connection error or unusable response |
| 502 | `VENDOR_AUTH_FAILED` | Vendor rejected our key (our configuration fault) |
| 502 | `VENDOR_REJECTED_REQUEST` | Vendor rejected our request with another 4xx |
| 503 | `VENDOR_UNAVAILABLE` | Circuit breaker is open; includes `Retry-After: 30` |
| 504 | `VENDOR_TIMEOUT` | Vendor did not answer in time |

When attempts fail in different ways, the last attempt decides the code.

## 3. Vendor API (mocked)

`POST /api/v1/commission-quotes`

| Header | Required | Notes |
|---|---|---|
| `api-key` | yes | Shared secret |
| `Content-Type: application/json` | yes | |
| `X-Correlation-ID` | no | Echoed back |
| `Idempotency-Key` | no | Our `recordId`; same value on every retry. The mock ignores it |

Request:

```json
{ "loanAmount": 25000000, "loanTermInMonths": 72, "riskBand": "LOW" }
```

Response 200:

```json
{
  "quoteId": "Q-0b9a6c1e-8f2d-4a57-b3c4-91d7e5a2f660",
  "commissionRate": 0.0125,
  "totalCommission": 312500
}
```

Response 422, amount above $20,000,000 (the mock's fixed response):

```json
{
  "type": "https://vendor.example.com/problems/amount-above-maximum",
  "title": "Amount above maximum",
  "status": 422,
  "detail": "Please contact customer support.",
  "code": "AMOUNT_ABOVE_MAXIMUM"
}
```

| Status | `code` | Backend treats it as |
|---|---|---|
| 200 | | `QUOTED` or `NO_COMMISSION` |
| 422 | `AMOUNT_ABOVE_MAXIMUM` | `REFERRED_TO_SUPPORT` (matched on `code`; our own message is shown) |
| 422 | any other | `VENDOR_REJECTED_REQUEST` |
| 400 | `INVALID_REQUEST` | `VENDOR_REJECTED_REQUEST` |
| 401 | `INVALID_API_KEY` | `VENDOR_AUTH_FAILED` |
| 500, 503, 504 | `SIMULATED_FAILURE` | retried, then `VENDOR_ERROR` or `VENDOR_TIMEOUT` |

A 504 that arrives after our 3 s timeout is seen as a timeout.

The backend accepts a 200 only if `quoteId` is not blank, `commissionRate` is between 0 and 1, and `totalCommission` is not negative. It ignores extra fields.
