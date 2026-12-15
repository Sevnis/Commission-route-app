# Task 6: Observability and hardening

[Back to delivery plan](../docs/08-delivery-plan.md)

## Goal

Operability and security hardening: logs that trace a request without leaking secrets, health/info endpoints, locked-down containers and headers — without building the deferred metrics stack.

## Covers

NFR-02, NFR-03, NFR-04 (deferred), NFR-05, NFR-11

## Instructions

1. **Logging** (doc 05 §4): plain-text console pattern `timestamp level [correlationId] logger - message` (`logback-spring.xml`). Events: `quote.recorded` INFO (every record field), `vendor.attempt.failed` WARN, `vendor.circuit.state_changed` WARN, `vendor.auth.failed` ERROR (status only), `request.failed` ERROR with stack trace for 500s only. Never log the API key, whole headers, or raw vendor bodies. The mock logs the correlation ID per request. (Structured/ECS JSON logging is deferred — NFR-02 as amended.)
2. **Management endpoints** (doc 05 §5): port 8081, not published by Compose. Expose only `health,info`; `show-details: never`; probes enabled with liveness = `livenessState` only and readiness = `readinessState` only, so a vendor outage never makes the backend "not ready" (NFR-03). `/actuator/info` serves build version (`META-INF/build-info.properties` via Boot's BuildInfo task) and git commit (`git.properties`, `unknown` outside a git checkout).
3. **Metrics deferred**: no Prometheus endpoint and no outcome counter in this POC (doc 05 §5, doc 09 superseded decisions). If metrics return, never use amounts/IDs as labels.
4. **Prod HTTPS guard** (NFR-11): with the `prod` profile active, startup fails unless `vendor.base-url` starts with `https://` (`ProdHttpsValidator`). Plain HTTP remains allowed for the local mock in other profiles. Known limits (accepted POC risk): prefix check only, profile must be remembered — revisit before wider release.
5. **Secrets** (NFR-05): API key from environment only (`VENDOR_API_KEY`), `.env` gitignored, `.env.example` carries a placeholder. Compose interpolation passes the same value to backend and mock; the documented default `dev-secret-key` applies only when unset (loopback POC — require the variable before any wider exposure).
6. **Browser/nginx hardening** (doc 05 §6): nginx security headers at server level (CSP `default-src 'self'; frame-ancestors 'none'`, `X-Content-Type-Options: nosniff`, `Referrer-Policy: no-referrer`), `client_max_body_size 16k`, 15 s proxy timeouts. Known gap: `server_tokens off` not set.
7. **Containers**: multi-stage builds, non-root runtime users (backend `appuser`, mock via compose `uid: "1000"` + entrypoint step-down, web unprivileged nginx). Vendor-mock base image pinned by digest; other bases currently float on tags — pin before release. Mock runtime jars are downloaded over HTTPS without checksums — accepted POC gap, pin checksums before release.
8. **Key-leak proof**: a test shows the API key never appears in logs or responses (wrong-key scenario AC-15 asserts the ERROR log line carries status only); a repo-wide grep for credentials must come back clean (dev/test placeholders only).

## Acceptance criteria

Done when:

- A test shows the API key never appears in logs or responses.
- A secret grep over the repo (excluding build output) finds no real credentials.
- Liveness and readiness return UP with the vendor down; `/actuator/env`, `/beans`, `/metrics`, `/heapdump` return 404 on the management port and actuator is absent on the API port.
- With the `prod` profile and an `http://` vendor URL, startup fails; with `https://` it starts.
