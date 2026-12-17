# Commission Quote App

React frontend + Spring Boot backend + WireMock vendor mock (Compose).
Money on every API is integer cents: $250,000.00 is `25000000`.

## AI Usage
Development is done following Spec Driven Development practice
1. The take home tasks is used as instruction prompt to Sonnet 5.5 - Extra effort to run a /grill-me session to produce a detailed specification of the application
2. The final set of specification documents are imported into Hermes agent
3. Using Hermes TUI with meta/muse-ember-1.1:free and nvidia/nemotron-3.5-super-vl:free, further /grill-me session produces Task files
4. Each tasks are run on fresh session and starts with /grill-me session to iron out ambiquity and ends with human code review (mostly backend parts, I am weak with frontend)
5. Final product undergoes human manual testing and code review

## Prerequisites

- Docker with Compose (to run the stack and the contract tests), or
- JDK 25.0.5.1+ and Node.js 24 LTS (for local builds/tests without Docker)

## Start the application

```bash
cp .env.example .env        # optional; sets VENDOR_API_KEY (default: dev-secret-key)
docker compose up --build -d
```

Wait until healthy, then open http://127.0.0.1:3000 :

```bash
for i in $(seq 1 30); do curl -fs http://127.0.0.1:8089/__admin/health >/dev/null 2>&1 && break; sleep 2; done
for i in $(seq 1 30); do out=$(docker compose exec -T backend curl -fs http://127.0.0.1:8081/actuator/health/liveness 2>/dev/null) && [ -n "$out" ] && echo "$out" && break; sleep 2; done
```

Ports (loopback only): web 3000 · backend 8080 (management 8081 internal) · vendor mock 8089.

Smoke check:

```bash
curl -s http://127.0.0.1:3000/api/v1/quotes -H 'Content-Type: application/json' \
  -d '{"loanAmount":25000000,"loanTermInMonths":72,"riskBand":"LOW"}'
# {"outcome":"QUOTED","commissionRate":0.0125,"totalCommission":312500,"quoteId":"Q-...",...}
```

Stop:

```bash
docker compose down
```

## Run the tests

Java (backend + vendor-mock: tests, Checkstyle, SpotBugs, JaCoCo, ArchUnit):

```bash
./gradlew check
```

Frontend (format, lint, typecheck, Vitest, build):

```bash
cd frontend && npm ci && npm run check
```

Dockerised contract tests (AC-01..22 against the real mock image; needs Docker):

```bash
docker compose build vendor-mock
./gradlew :backend:test \
  --tests "*VendorMockIntegrationTest" \
  --tests "*BreakerArithmeticIntegrationTest" \
  --tests "*CircuitHalfOpenIntegrationTest" \
  --tests "*WrongKeyIntegrationTest"
```

These skip automatically when Docker is unavailable.
