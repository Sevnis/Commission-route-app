# Task 7: Finish

[Back to delivery plan](../docs/08-delivery-plan.md)

## Goal

Prove the whole system from a clean checkout: README instructions work, the latency budget holds, and every acceptance criterion passes against the dockerised mock.

## Covers

NFR-06, NFR-07, NFR-09, NFR-10 · UI-13 (manual check)

## Instructions

1. **Clean-checkout rehearsal**: snapshot the committed tree (`git archive HEAD` to a fresh directory — no build output, no `.git`), then follow the README exactly: `./gradlew check`, `cd frontend && npm ci && npm run check`, `docker compose up --build -d`, wait loops, smoke curls. Note every friction point (missing step, unclear env var, port clash) and fix the README, not the reader.
2. **Dockerised contract suite**: build the mock image first (`docker compose build vendor-mock`), then run the four Testcontainers classes (VendorMock, BreakerArithmetic, CircuitHalfOpen, WrongKey). They skip cleanly without Docker — a skipped run does not count as passing.
3. **Latency spot-check (NFR-07)**: with `MOCK_FAILURE_RATE=0` and mock delays zeroed (`MOCK_MIN_DELAY_MS=0`, `MOCK_MAX_DELAY_MS=0` — passed through compose), warm up, then time 100 sequential backend-direct calls (:8080) and 100 vendor-direct calls (:8089) with the same payload. Overhead = backend p95 − vendor p95 must be < 100 ms. (With default mock delays the same paired comparison also works: identical delay distribution both sides.)
4. **Manual accessibility check (UI-13, NFR-09)** in current Chrome and Edge: keyboard-only pass (tab order, visible focus, Enter/Space submit, focus to first invalid field; field errors linked via `aria-describedby` with `aria-invalid`) and a screen-reader pass (labels/hints read, loading/result announced via the always-present `role="status"` region, errors via `role="alert"`, reference ID read) at 100% and 200% zoom, down to 320px width (doc 06 §6). Automated axe/browser suites were dropped by POC decision (doc 09) — this manual check is their replacement and stays a release checklist item.
5. **README**: minimal, accurate run instructions — prerequisites, Compose start/stop with health waits and a smoke check, every test command (including the mock-image prerequisite), the env-var note and the integer-cents money note. Every command in it must have been run during the rehearsal; do not pad it with API tables or architecture prose.
6. **Final gate sweep**: `./gradlew check` (JaCoCo 99% per Java module), `npm run check` (99% thresholds), dockerised suite green where Docker exists, `docker compose config` valid. No new TODOs without a tracked note (doc 07 §8).

## Acceptance criteria

Done when:

- All acceptance criteria AC-01 to AC-22 pass as automated tests (dockerised suite green on a Docker host).
- NFR-07 measured overhead < 100 ms at p95 (record both p95s in the PR/commit notes).
- Someone new can run the system and tests by following the README from a clean checkout (rehearsal evidence attached).
- The manual keyboard/screen-reader checklist has been executed and noted.
