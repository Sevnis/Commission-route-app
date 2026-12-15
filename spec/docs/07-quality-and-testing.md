# 07 Quality and testing

[Back to SPEC](../SPEC.md)

## 1. Test layers

| Layer | Scope | Tools | Covers |
|---|---|---|---|
| Backend unit | Domain, service, validation, mapping | JUnit 6, AssertJ, Mockito | Rules and branches |
| Backend web | Controller and error handling | Spring MVC test support | API contract, ProblemDetail |
| Backend vendor client | HTTP client, retry, breaker | In-process WireMock | Timeouts, faults, bad responses |
| Mock unit | Extension classes | JUnit 6, fixed random source | Calculation, key check, chaos |
| Integration | Backend with the **dockerised** mock | Testcontainers | AC-01 to AC-22 |
| Architecture | Package rules | ArchUnit | Dependencies |
| Front-end unit and component | Page behaviour | Vitest, Testing Library | Forms, states, messages |
**POC scope (Dec 2026):** browser end-to-end tests and automated axe accessibility checks are not included. User journeys are covered by the front-end component tests plus the dockerised integration suite (AC-01 to AC-22); accessibility by component tests and the manual check in section 2.

Naming: Java tests `*Test` and integration tests `*IntegrationTest`, all run by the Gradle `test` task. The dockerised suites are Testcontainers classes that skip when Docker is unavailable. Name or tag tests with requirement IDs, for example `@Tag("API-03")`.

## 2. End-to-end scenarios (status)

These scenarios were specified for browser tests. By POC decision (Dec 2026) there is no Playwright suite: scenarios 1-6 are covered at API level by the dockerised AC-01 to AC-22 suite and the component tests, scenario 7 remains a manual check, and scenario 8 (axe) is dropped. The list is kept as the behavioural checklist.

1. Successful quote shows amount, rate and quote ID.
2. Amount below $200 shows "No commission payable".
3. Amount above $20m shows "Please contact customer support".
4. Invalid term shows a field error and sends no request.
5. Vendor forced to fail shows the error message and reference; after reset, pressing the button again succeeds.
6. Loading state is visible while the vendor is delayed.
7. The whole form can be completed by keyboard.
8. No accessibility violations in idle, error and result states.

There is no `compose.e2e.yaml`. The dockerised suite achieves the same isolation by starting the mock container with `MOCK_FAILURE_RATE=0` (and zero delays where needed), and the test profile raises the breaker window/minimum calls to 1000 for most tests (breaker-specific classes override back to 20/20). Both breaker values are needed. Breaker behaviour is tested in the backend layers.

For scenario 6, add a priority-1 stub with a fixed delay and a fixed 200 body; the normal stub's delay comes from the extension.

Automated accessibility tools find only some problems. Do one manual keyboard and screen-reader check before release.

## 3. Test rules

- Fake time and random sources; no `Thread.sleep` to wait for results.
- Use short timeouts and backoff in tests, except where AC-18 checks real values.
- Each test resets mock stubs and the circuit breaker.
- Tests run in any order.
- A flaky test is a defect; do not add automatic reruns.
- A separate smoke test runs the real random mock to show that chaos is on: with a failure rate of 1, every call fails; with 0, none do.

## 4. Coverage and mutation testing

| Module | Tool | Gate | Allowed exclusions |
|---|---|---|---|
| Backend (unit and integration merged) | JaCoCo | 99% line and branch | application start class |
| Vendor mock | JaCoCo | 99% line and branch | none |
| Front end | Vitest v8 | 99% lines, branches, functions, statements | `main.tsx`, type-only files |

Adding an exclusion needs a reason in the pull request. Tests must assert behaviour; coverage alone proves only that code ran.

**Mutation testing** was removed by POC scope decision (Dec 2026): the PIT plugin and its targets were deleted rather than left advisory. Behaviour is guarded by the 99% coverage gates above plus assertion-focused tests (including exact vendor-call counts in the dockerised suite). See [risks](09-decisions.md#3-risks).

## 5. Code checks

### Java

| Tool | Setting |
|---|---|
| Compiler | `--release 25 -Xlint:all,-processing -Werror` |
| Checkstyle | Bundled `google_checks.xml`; warnings fail the build |
| SpotBugs | Effort max, threshold medium, with the `findsecbugs` plugin |
| ArchUnit | Rules in [architecture](02-architecture.md#5-backend-structure) |
| Gradle build checks | Java toolchain 25 (patched build); version catalog + `failOnVersionConflict()` so dependency versions cannot silently diverge |

There is no auto-formatter. `.editorconfig` sets UTF-8, final newline and 2-space indentation to match Google style. A suppression needs a comment saying why.

### Front end

| Tool | Setting |
|---|---|
| TypeScript | `strict`, `noUncheckedIndexedAccess`, no emit |
| ESLint | `typescript-eslint` strict type-checked, `react-hooks`; zero warnings |
| Prettier | `--check` via `npm run check` |

Accessibility is covered by component tests and the manual keyboard/screen-reader check (section 2); automated axe checks were dropped by POC scope decision.

## 6. Commands

| Command | Does |
|---|---|
| `docker compose up --build` | Run everything |
| `docker compose build vendor-mock` | Build the mock image (needed before integration tests) |
| `./gradlew check` | All Java checks and tests |
| `npm ci && npm run check` | Lint, format check, type check, tests with coverage, build |
| `./gradlew :backend:test` (contract classes) | Dockerised AC-01..22 suite against the mock image (skips without Docker) |

## 7. Local gates (no CI)

There is no CI pipeline in this POC (scope decision, Dec 2026). Every gate above runs locally with the commands in section 6; the dockerised suite additionally needs a Docker daemon. Revisit CI (jobs, branch protection, secret/dependency/container scans) before wider release.


## 8. Definition of done

- Acceptance criteria for the task pass as automated tests.
- All gates above pass.
- OpenAPI files and documents match the behaviour.
- No new TODOs without a tracked issue.
- README instructions work from a clean checkout.
