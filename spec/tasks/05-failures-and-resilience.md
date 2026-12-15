# Task 5: Failures and resilience

[Back to delivery plan](../docs/08-delivery-plan.md)

## Goal

The mock's chaos modes and the backend's timeouts/retries/circuit breaker work together exactly as specified — including exact vendor call counts, which the dockerised suite asserts.

## Covers

VI-03, VI-04, VI-05, VI-06, VI-07 · VM-05, VM-06 · UI-04, UI-08, UI-12 · NFR-08

## Instructions

1. **Mock chaos** (doc 04 §4): `ChaosPolicy` with injected random source. After api-key and body checks (never random), each valid request: with probability `MOCK_FAILURE_RATE` (default 0.2) fail in equal thirds — 500 after a normal delay, 503 after a normal delay, or 504-class too-slow (`MOCK_TIMEOUT_DELAY_MS`, default 5000, must exceed the backend's 3 s read timeout). Normal delay is uniform in [`MOCK_MIN_DELAY_MS`=100, `MOCK_MAX_DELAY_MS`=800] and applies to successful responses too (VM-06). Settings come from env (`MockSettings`); missing key or unparseable numbers stop startup.
2. **Timeouts** (VI-03, doc 05 §1): connect 1 s, read 3 s per attempt — env-tunable (`VENDOR_CONNECTTIMEOUT`, `VENDOR_READTIMEOUT`). Worst case ≈ 3 attempts + backoff ≈ 10 s, inside the 15 s nginx/browser limits (NFR-08).
3. **Retry** (VI-04/VI-05): core Resilience4j wired in Java, Retry wrapping the breaker so each attempt is counted. Max 3 attempts, exponential backoff 200ms ×2 with jitter factor 0.5 (`IntervalFunction.ofExponentialRandomBackoff`). Retry only timeouts, connection errors and vendor 500/502/503/504. Never retry 4xx, 422, unparseable bodies, or an open breaker.
4. **Circuit breaker** (VI-06, doc 05 §2): window = last 20 attempts, minimum 20, opens at ≥50% failures, stays open 30 s, half-open allows 3 trial calls, auto-transition to half-open. Counted failures: timeout/unreachable/5xx/invalid-response. Ignored: 401/403/other 4xx. 422 above-maximum counts as success. On state transition log `vendor.circuit.state_changed from={} to={}` (WARN).
5. **Failure mapping** (VI-07, doc 03 §2): every failed attempt logs `vendor.attempt.failed` (WARN: attempt, type, status, durationMs); auth failures additionally log `vendor.auth.failed` (ERROR, status only — never the key). Final mapping: timeouts → 504 `VENDOR_TIMEOUT`; breaker open → 503 `VENDOR_UNAVAILABLE` + `Retry-After: 30`; vendor 401/403 → 502 `VENDOR_AUTH_FAILED`; other vendor 4xx → 502 `VENDOR_REJECTED_REQUEST`; 5xx/unreachable/invalid response → 502 `VENDOR_ERROR`. When attempts fail differently, the last attempt decides the code.
6. **Frontend states**: button disabled + "Generating…" while running, result/error cleared when a new request starts (UI-04, UI-08), browser gives up after 15 s (`AbortSignal.timeout`) with "Cannot reach the server. Check your connection and try again." (UI-12, doc 06 §5).
7. **Forcing behaviour in tests** (doc 04 §5): no test switches in the extension — use the WireMock admin API (priority-1 stub overrides, `__admin/mappings/reset` restores; scenarios for fail-twice-then-succeed). Deterministic runs use `MOCK_FAILURE_RATE=0`.
8. **Tests**: in-process WireMock for classification/retry matrix; dockerised Testcontainers suite for exact counts (AC-15..21) including real timeout timing (AC-18: 3 attempts under 12 s with real 1s/3s values, breaker classes override window/minimum back to 20/20, and the half-open class shortens the open duration). Test rules (doc 07 §3): fake time/random where possible, no `Thread.sleep` waits, no reruns, order-independent via per-test stub/breaker resets.

## Acceptance criteria

| # | Given | Then |
|---|---|---|
| AC-15 | Backend configured with a wrong key | 502 `VENDOR_AUTH_FAILED`, exactly 1 vendor call, ERROR log without the key |
| AC-16 | Vendor fails twice, then succeeds | 200 to the user, 3 vendor calls |
| AC-17 | Vendor always returns 503 | 502 `VENDOR_ERROR` after 3 vendor calls |
| AC-18 | Vendor always too slow | 504 `VENDOR_TIMEOUT` after 3 attempts, in under 12 s |
| AC-19 | Vendor returns 400 | 502 `VENDOR_REJECTED_REQUEST`, 1 vendor call |
| AC-20 | Fresh start, vendor always 503, 7 requests | Requests 1 to 6 get 502; request 7 gets 503 `VENDOR_UNAVAILABLE` with `Retry-After`; the vendor received exactly 20 calls |
| AC-21 | Circuit open for 30 s, vendor healthy again | Trial calls succeed and the circuit closes |

Done when AC-15 to AC-21 pass against the dockerised mock with exact call counts.
