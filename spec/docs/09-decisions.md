# 09 Decisions, versions, risks and open questions

[Back to SPEC](../SPEC.md)

## 1. Decision log

### Agreed with the product owner (13 December 2026)

| # | Topic | Decision |
|---|---|---|
| Q1 | Audience | Coding agent with human review |
| Q2 | Stack | React front end kept as simple as possible; Java Spring Boot back end |
| Q3 | Contract | No vendor document; define sensible paths around the given fields; add enterprise basics and ProblemDetail |
| Q4 | Calculation | Placeholder rates; dockerised WireMock for local end-to-end integration |
| Q5, Q11 | Limits | Backend checks amount is not negative and term is 1 to 40 years; risk band is an enum; the vendor answers below $200 and above $20m with fixed responses |
| Q6, Q12 | Chaos | 20% failures and 100 to 800 ms delay, through a custom WireMock extension |
| Q7 | Storage | None in MVP; shape the data for a database later |
| Q8 | Sign-in | None; internal network only |
| Q9 | Running | Docker Compose and GitHub Actions; no cloud yet |
| Q10, Q17 | Quality | Lint, type checks, integration and browser tests, accessibility, 99% coverage, mutation testing on business rules |
| Q13 | Resilience | 2 retries with jitter and a circuit breaker |
| Q14 | Application ID | Optional field, not sent to the vendor |
| Q15 | Versions | Java 25, Gradle, Spring Boot 4.2 |
| Q16 | Front end | One page, Vite, one CSS file, no UI or state libraries |
| Q18 | Documents | One main specification plus detailed files |
| | Code checks | Checkstyle, SpotBugs, ArchUnit, ESLint, Prettier. **Spotless removed** |

### Made while writing, open to change

| Choice | Reason |
|---|---|
| Term stored and sent as months, 12 to 480 | Matches the contract field. Replaces the earlier 1 to 360 proposal |
| Zero amount allowed | "Only check the amount is not negative" |
| 2 decimal places, 12 whole digits | Protects against absurd input |
| 422 for above maximum | Keeps the agreed success response unchanged |
| Limit outcomes return 200 from our API | They are business answers, not faults |
| Resilience4j core libraries, wired in code | Visible ordering; no dependency on Boot integration |
| Own mock image | Official image bundles a vulnerable Java |
| TypeScript 6.0, not 7 | `typescript-eslint` supports versions below 6.1 |
| Google Java style | A ready-made standard with no custom rules to maintain |
| Breaker 20 attempts, 50%, 30 s | Unlikely to trip at the mock's normal failure rate |
| Mutation gate 90% | Strict but leaves room for equivalent mutants |

### Superseded by POC scope decisions (December 2026)

| Earlier decision | Now |
|---|---|
| Q9 GitHub Actions in CI | No CI pipeline; all gates run locally (doc 07 §7) |
| Q10/Q17 browser tests, accessibility automation, mutation testing | Dropped: front-end component tests + dockerised AC suite + manual keyboard/screen-reader check instead |
| Mutation gate 90% (above) | Removed with the PIT plugin; 99% coverage gates retained |

## 2. Versions

Checked on 13 December 2026. Front-end versions come from the npm registry; Java versions come from public web pages. **Nothing here has been compiled or run together**, which is why Task 1 is a compatibility check.

| Item | Version |
|---|---|
| Java | 25, patched build 25.0.5.1 or later |
| Spring Boot | 4.2.0 |
| Gradle | 9.9.4 (wrapper pinned; Kotlin DSL, version catalog) |
| Resilience4j | 2.4.0 |
| WireMock | 3.13.2 (4.x is still beta) |
| Testcontainers | 1.21.4 (pinned aligned pair; 2.x publishes no junit-jupiter artifact) |
| ArchUnit | 1.5.1, `archunit-junit6` |
| JaCoCo | 0.8.16 |
| Checkstyle | 14.x |
| SpotBugs Gradle plugin 6.5.15, findsecbugs 1.14.0, Lombok 1.18.48 | pinned in `gradle/libs.versions.toml`; verified in Task 1 spike (Lombok added later, plain classes only) |
| Node.js | 24 LTS |
| React | 19.3 |
| Vite | 8.4 |
| TypeScript | 6.0.3 |
| ESLint / typescript-eslint | 10.17 / 8.75 |
| Prettier | 3.10 |
| Vitest | 5.1 |
| Testing Library (React) | 16.3 |
| Playwright / axe | not installed (browser/axe tests dropped, see above) |

## 3. Risks

| Risk | Effect | Response |
|---|---|---|
| **CVE-2026-114938 ("Java4Shell")**, a remote code execution flaw in Java 17, 21, 25 and 27 | Unpatched runtimes are exploitable on some processors | Require 17.0.21.1 / 25.0.5.1 or later everywhere; scan images ([source](https://www.dynatrace.com/news/blog/java4shell-cve-2026-114938-which-java-runtimes-are-affected-and-how-to-fix-them/)). Check other Java systems you own too |
| Real vendor differs from the mock | Rework in the `vendor` package | Ask the questions below early |
| PIT may not work with JUnit 6 | Mutation gate blocked | Resolved by removal (Dec 2026): PIT dropped from POC scope rather than left advisory |
| WireMock extension on Java 25 untested | Mock image change | Test in Task 1; patched Java 17 as fallback |
| No sign-in | Anyone on the network can use it | Keep internal; add sign-in before wider release |
| 99% coverage | Can encourage tests with weak assertions | Review assertions; exact vendor-call-count tests in the dockerised suite |
| Duplicate vendor quotes on retry | Extra quotes at the vendor | Confirm idempotency |

## 4. Questions for the vendor

1. Real URL, sandbox availability and key rotation process?
2. Do you honour `Idempotency-Key`?
3. How do you respond below $200 and above $20,000,000?
4. What error format and status codes do you use?
5. Are there rate limits, and do you send 429 with `Retry-After`?
6. Is commission inclusive of GST, and how do you round?
7. What response time do you commit to?
