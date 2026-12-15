# 05 Resilience, observability and security

[Back to SPEC](../SPEC.md)

## 1. Timeouts

| Where | Limit |
|---|---|
| Backend to vendor, connect | 1 s |
| Backend to vendor, response | 3 s per attempt |
| nginx to backend | 15 s |
| Browser to nginx | 15 s |

Three attempts plus backoff take at most about 10 s if connections open normally, so the browser does not give up first.

## 2. Retry and circuit breaker

Use the framework-independent `resilience4j-retry` and `resilience4j-circuitbreaker` libraries and wire them in Java. This avoids depending on the Spring Boot starter and its annotation processing, and makes the order visible:

```java
Supplier<VendorResult> attempt =
        CircuitBreaker.decorateSupplier(breaker, () -> callVendor(request, context));
return Retry.decorateSupplier(retry, attempt).get();
```

Retry wraps the breaker, so **each attempt** is counted and an open breaker ends the retries at once.

Backoff: `IntervalFunction.ofExponentialRandomBackoff(Duration.ofMillis(200), 2.0, 0.5)`, which waits about 200 ms then 400 ms, each varied by up to 50%.

| Failure | Retried | Counted by breaker |
|---|---|---|
| Timeout, connection error, 500, 502, 503, 504 | yes | yes |
| Unusable response or other 5xx | no | yes |
| 401, 403, other 4xx | no | ignored |
| 422 above maximum | no | success |
| Breaker open | no | not applicable |

| Breaker setting | Value |
|---|---|
| Window | last 20 attempts |
| Minimum before judging | 20 attempts |
| Opens at | 50% failures |
| Stays open | 30 s |
| Trial calls when half-open | 3 |
| Moves to half-open | automatically |

With the mock's 20% failure rate, the chance that 10 or more of 20 independent attempts fail is about 0.3%, so normal demos rarely trip the breaker.

**Duplicate risk:** a timed-out attempt may still have succeeded at the vendor. The `Idempotency-Key` header only helps if the real vendor honours it.

## 3. Correlation ID

1. A servlet filter reads `X-Correlation-ID`, validates it, or creates a UUID.
2. It puts it in the logging context (MDC) and on the response.
3. The vendor client forwards it.
4. It is included in every ProblemDetail and quote record.
5. The filter clears the logging context when the request ends.

The pattern check stops attackers writing fake log lines through the header.

## 4. Logging

Logging is plain-text console output (`logback-spring.xml`): timestamp, level, `[correlationId]`, logger, message. Structured/ECS JSON logging is deferred.

| Event | Level | Fields |
|---|---|---|
| `quote.recorded` | INFO | every quote record field |
| `vendor.attempt.failed` | WARN | attempt number, failure type, status, duration |
| `vendor.circuit.state_changed` | WARN | from, to |
| `vendor.auth.failed` | ERROR | status only |
| `request.failed` | ERROR | exception with stack trace (500 only) |

Never log the API key, request headers as a whole, or raw vendor bodies. There is no customer name or contact detail anywhere in the MVP; keep it that way. Treat amounts and application IDs as business-confidential when choosing who can read logs.

The mock logs the correlation ID of each request.

## 5. Health and metrics

Management port 8081, not forwarded by nginx:

| Endpoint | Use |
|---|---|
| `/actuator/health/liveness` | Restart the container if it fails |
| `/actuator/health/readiness` | Accept traffic. **Does not check the vendor** |
| `/actuator/info` | Build version and Git commit |
Only `health` and `info` are exposed. A Prometheus endpoint and an outcome counter (`quote_outcomes_total{outcome=...}`) were dropped by POC scope decision (Dec 2026); if metrics return, never use amounts or IDs as labels.

## 6. Security

**Accepted MVP risk:** there is no user sign-in. Anyone who can reach the page can generate quotes, so it must stay on an internal network. Do not deploy it wider without adding authentication.

| Area | Control |
|---|---|
| Secrets | Environment variables only; `.env` ignored by Git; no committed secrets (manual grep at review) |
| Input | Server-side validation; request body limit 16 KB at nginx |
| Browser headers | `Content-Security-Policy: default-src 'self'; frame-ancestors 'none'`, `X-Content-Type-Options: nosniff`, `Referrer-Policy: no-referrer` |
| Errors | Generic messages; details only in logs |
| Management | Separate port, not published |
| Containers | Multi-stage builds, non-root users; vendor-mock base pinned by digest (other bases float on tags — pin before release) |
| Dependencies | No vulnerability scanner wired in the POC (accepted gap, revisit before wider release); `npm audit` was clean at the Dec 2026 review |
| Transport | HTTPS to the real vendor is mandatory; plain HTTP is allowed only to the local mock. Terminate TLS for users before deployment |

Fail startup if `vendor.base-url` is not HTTPS while a `prod` profile is active.
