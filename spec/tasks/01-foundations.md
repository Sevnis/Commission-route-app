# Task 1: Foundations and compatibility check

[Back to delivery plan](../docs/08-delivery-plan.md)

## Goal

Prove the chosen stack works together and put the quality gates in place before any feature code: a Gradle multi-project build, an empty backend with a health endpoint, an empty vendor-mock module whose image answers `/__admin/health`, and a React starter page.

## Covers

- Build system and quality gates (doc 07 §5) — gates are part of this task, not a later add-on
- Versions pinned in [doc 09 §2](../docs/09-decisions.md#2-versions): Java 25 (patched build ≥ 25.0.5.1), Spring Boot 4.2.0, Gradle 9.9.4, Node 24 LTS

## Instructions

1. Create the repository layout of doc 02 §4: `backend/` and `vendor-mock/` as Gradle subprojects, `frontend/`, `spec/`, `config/checkstyle/`, root `compose.yaml`, `.env.example` (only `VENDOR_API_KEY`).
2. Gradle wrapper 9.9.4 with Kotlin DSL; `settings.gradle.kts` includes both subprojects; all dependency and plugin versions live in `gradle/libs.versions.toml` (single source of truth, doc 07 §5). Add Lombok 1.18.48 there and wire `compileOnly` + `annotationProcessor` (main and test) in the backend — used only on plain classes (`@RequiredArgsConstructor`, `@Slf4j`, doc 02 §8); records stay Lombok-free.
3. Root build (`build.gradle.kts`) applies the shared gates to every subproject: Java toolchain 25; compiler `--release 25 -Xlint:all,-processing -Werror`; bundled `config/checkstyle/google_checks.xml` with `maxWarnings = 0`; JaCoCo 99% line and branch per module; `verifyJdkPatch` task (fails below JDK 25.0.5.1) wired into `check`; `failOnVersionConflict()` for the backend (vendor-mock exempt — WireMock's own transitive graph conflicts internally).
4. Per-subproject SpotBugs: effort max, threshold medium, plus the findsecbugs plugin (backend and vendor-mock build files).
5. Backend skeleton: `@ConfigurationProperties` vendor record (validated, so missing `VENDOR_BASE_URL`/`VENDOR_API_KEY` stops startup — VI-02), actuator on management port 8081 exposing only `health,info` with `show-details: never` and liveness/readiness probe groups that do not include any vendor indicator (NFR-03).
6. Vendor-mock skeleton: WireMock extension module compiled to release 17 (so it loads inside WireMock's JVM), trivial extension registered via `META-INF/services/com.github.tomakehurst.wiremock.extension.Extension`, priority-5 mapping for `POST /api/v1/commission-quotes`, Docker image answering `GET /__admin/health` (doc 04 §6).
7. Frontend skeleton: Vite + React + TypeScript strict (`noUncheckedIndexedAccess`), one page, ESLint (typescript-eslint strict type-checked) and Prettier wired into `npm run check`; Vitest + jsdom + Testing Library set up with coverage thresholds (doc 07 §5).
8. `.editorconfig`: UTF-8, final newline, 2-space indent. There is no auto-formatter gate; google-java-format is applied manually.
9. There is **no CI pipeline** in this POC (doc 09 superseded decisions): every gate runs locally via `./gradlew check` and `npm run check`.

## Acceptance criteria

Done when (doc 08 Task 1):

- `./gradlew check` and `npm run check` pass locally.
- A deliberately bad file makes each of Checkstyle, SpotBugs, ArchUnit (once the architecture test exists — Task 2+), ESLint and Prettier fail, then is removed.
- The mock image builds, loads a trivial extension through the service file and answers `/__admin/health`.
- Every Java image and build JDK reports a patched version (≥ 25.0.5.1 backend, ≥ 17.0.21.1-equivalent patched runtime for the mock image).
- Exact versions are pinned in `gradle/libs.versions.toml` and recorded in doc 09 §2.

If a compatibility check fails, stop and report it with options. Do not silently downgrade.
