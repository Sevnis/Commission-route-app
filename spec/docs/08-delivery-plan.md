# 08 Delivery plan

[Back to SPEC](../SPEC.md)

Do the tasks in order. Each one leaves a working system with **all quality gates green**, including 99% coverage. Write the failing test first where practical.

Status (Dec 2026): Tasks 1-6 and the Task 7 performance/README items are implemented. Browser end-to-end tests, the mutation gate and CI were dropped by POC scope decisions (see doc 09).

## Task 1: Foundations and compatibility check

Build the repository layout, root Gradle multi-project build (Kotlin DSL, version catalog, wrapper), empty backend with health endpoint, empty vendor mock module, React starter page, all code checks, coverage gates and `.env.example`.

Done when:
- [ ] `./gradlew check` and `npm run check` pass locally
- [ ] A deliberately bad file makes each of Checkstyle, SpotBugs, ArchUnit, ESLint and Prettier fail, then is removed
- [ ] The mock image builds, loads a trivial extension and answers `/__admin/health` (see [mock image](04-vendor-mock.md#6-docker-image))
- [ ] Every Java image and build JDK reports a patched version
- [ ] Exact versions are pinned and recorded in [decisions](09-decisions.md#2-versions)

If a compatibility check fails, stop and report it with options. Do not silently downgrade.

## Task 2: First working quote, end to end

Form, backend endpoint, vendor client with `api-key`, mock with key check and calculation, result display, Compose.

Covers: UI-01 to UI-03, UI-05, API-01, VI-01, VI-02, VM-01 to VM-03, VM-07, NFR-01, NFR-05
Done when: AC-01 to AC-05, AC-08 and AC-14 pass, and a person can get a quote in the browser.

## Task 3: Limits and outcomes

$200 and $20,000,000 handling in the mock, outcomes in the backend and page, quote record.

Covers: API-07, API-11 to API-13, VM-04, UI-06, UI-07
Done when: AC-06, AC-07 and AC-09 pass.

## Task 4: Validation, errors and correlation ID

Server and browser validation, ProblemDetail for every error, correlation filter, contract tests against the OpenAPI files.

Covers: API-02 to API-06, API-08 to API-10, UI-09 to UI-11
Done when: AC-10 to AC-13 and AC-22 pass.

## Task 5: Failures and resilience

Chaos and delays in the mock, timeouts, retry, circuit breaker, loading and error states.

Covers: VI-03 to VI-07, VM-05, VM-06, UI-04, UI-08, UI-12, NFR-08
Done when: AC-15 to AC-21 pass.

## Task 6: Observability and hardening

Logs, management port, security headers, non-root images.

Covers: NFR-02 to NFR-05, NFR-11
Done when: a test shows the API key never appears in logs or responses, and a secret grep over the repo is clean.

## Task 7: Finish

Performance check (NFR-07), README. (End-to-end browser scenarios, accessibility automation and the mutation gate were dropped — see the status note above.)

Covers: UI-13, NFR-06, NFR-07, NFR-09, NFR-10
Done when: all [end-to-end scenarios](07-quality-and-testing.md#2-required-end-to-end-scenarios) pass and someone new can run the system from the README.

## Instructions for a coding agent

- One task per pull request, listing the requirement IDs it covers.
- Follow the contracts; propose a change to them before changing behaviour.
- Never weaken a gate, add an exclusion or skip a test to make a build pass without saying so.
- Never commit a real key.
