# 04 Vendor mock

[Back to SPEC](../SPEC.md)

## 1. Why WireMock plus an extension

Open-source WireMock can return fixed responses, delays and faults. It cannot calculate commission, and the percentage-based random failure feature found during research is part of the hosted WireMock Cloud product. A small Java extension adds both, and everything else (stubs, admin API, request log) is standard WireMock.

## 2. Design

One stub mapping sends quote requests to the extension:

```json
{
  "priority": 5,
  "request": { "method": "POST", "urlPath": "/api/v1/commission-quotes" },
  "response": { "status": 200, "transformers": ["commission-quote"] }
}
```

The extension implements `ResponseDefinitionTransformerV2`, is named `commission-quote`, and returns `false` from `applyGlobally()`.

| Class | Responsibility |
|---|---|
| `CommissionQuoteTransformer` | WireMock glue only: runs the steps below and builds the response |
| `ApiKeyPolicy` | Constant-time comparison of `api-key` with `VENDOR_API_KEY` |
| `QuoteRequestParser` | Reads and checks the body |
| `ChaosPolicy` | Decides failure mode and delay, using an injected random generator |
| `CommissionCalculator` | Pure business rules, `BigDecimal` only |
| `MockSettings` | Reads environment variables; stops startup on a missing API key or unparseable number (out-of-range numbers pass through) |

Processing order:

1. **API key.** Missing or wrong: 401.
2. **Body.** Missing field, wrong type, negative amount, term not a positive whole number or unknown risk band: 400.
3. **Chaos.** Maybe fail (section 4).
4. **Limits.** Above $20,000,000 (2,000,000,000 cents): 422.
5. **Calculate** and return 200.

Steps 1 and 2 are never random, so security and validation tests are repeatable.

Register the extension with a `META-INF/services/com.github.tomakehurst.wiremock.extension.Extension` file.

## 3. Business rules

| Input | Result |
|---|---|
| `loanAmount` < 20,000 cents ($200) | rate 0, commission 0 cents |
| `loanAmount` > 2,000,000,000 cents ($20,000,000) | 422 `AMOUNT_ABOVE_MAXIMUM` |
| otherwise | rate = base + loading; commission = amount × rate, `HALF_UP` to whole cents (2dp in dollars) |

Wire amounts are integer cents (see the money note in [03-api-contracts](03-api-contracts.md)).

| Risk band | Base rate |
|---|---|
| LOW | 0.0100 |
| MEDIUM | 0.0150 |
| HIGH | 0.0200 |

Loading: `+0.0025` when `loanTermInMonths` > 60.

The mock does not apply the 12 to 480 month rule; that belongs to our backend.

`quoteId` is `Q-` followed by a random UUID.

## 4. Failure simulation

| Variable | Default | Meaning |
|---|---|---|
| `VENDOR_API_KEY` | required | Expected key |
| `MOCK_FAILURE_RATE` | `0.2` | Share of valid requests that fail, 0 to 1 |
| `MOCK_MIN_DELAY_MS` | `100` | Lowest normal delay |
| `MOCK_MAX_DELAY_MS` | `800` | Highest normal delay |
| `MOCK_TIMEOUT_DELAY_MS` | `5000` | Delay for the too-slow failure; must exceed the backend's 3 s timeout |

A failing request picks one of three modes with equal chance:

| Mode | Response |
|---|---|
| Server error | 500 after a normal delay |
| Unavailable | 503 after a normal delay |
| Too slow | 504 after `MOCK_TIMEOUT_DELAY_MS` |

Each request is decided independently. With 3 attempts and a 20% failure rate, a user sees an error about 1 time in 125.

## 5. Forcing behaviour in tests

Do not add test switches to the extension. Use WireMock's admin API to add a stub with `"priority": 1`, which overrides the normal one, then reset.

Always fail:

```bash
curl -X POST http://localhost:8089/__admin/mappings -d '{
  "priority": 1,
  "request": { "method": "POST", "urlPath": "/api/v1/commission-quotes" },
  "response": { "status": 503 }
}'
# restore the mapping files
curl -X POST http://localhost:8089/__admin/mappings/reset
```

"Fail twice, then succeed" uses WireMock **scenarios**: two priority-1 stubs that each advance the scenario state. In the third state no priority-1 stub matches, so the normal stub answers.

For repeatable tests, start the container with `MOCK_FAILURE_RATE=0` and both delay settings at `0`.

## 6. Docker image

The mock runs on the official `wiremock/wiremock` image, pinned by digest. Its current build ships a patched JRE 17; the older `3.13.2-2` tag rides JRE 11 and cannot load this release-17 extension, which is why the digest (not the tag) is pinned.

1. **Build stage** (Gradle, JDK 25): package the extension jar and stage its Jackson dependencies.
2. **Run stage** (official image): the extension jar and Jackson jars go to `/var/wiremock/extensions/`; `slf4j-api` and the Jackson jars are also downloaded into `/var/wiremock/lib/` because the WireMock standalone jar relocates its own slf4j copy; mappings go to `/home/wiremock/mappings/`. Registration is by service file — the image entrypoint's classpath already includes both directories, so `wiremock.Run` loads the extension with no `--extensions` flag. Compose sets `uid: "1000"` so the entrypoint chowns the home directory and steps down to a non-root user.

Health check: `GET /__admin/health`.

## 7. Limits of the mock

- The admin API has no authentication, and the request log records headers including the key. Run locally only, never with a real key, never on a shared or public network.
- It proves our handling of the agreed contract, not how the real vendor behaves. Run a contract check against their sandbox as soon as one exists.
