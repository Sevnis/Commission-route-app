# Task 3: Limits and outcomes

[Back to delivery plan](../docs/08-delivery-plan.md)

## Goal

The vendor's two business limits become the other two outcomes: below $200 → `NO_COMMISSION`, above $20,000,000 → `REFERRED_TO_SUPPORT`. The backend applies no limits of its own (API-07).

## Covers

API-07, API-11, API-12, API-13 · VM-04 · UI-06, UI-07

## Instructions

1. **Mock limits** (doc 04 §3, after body parse, before calculate): `loanAmountCents < 20_000` → normal 200 quote with rate 0 and commission 0 (still a real `Q-...` quoteId); `loanAmountCents > 2_000_000_000` → 422 ProblemDetail with code `AMOUNT_ABOVE_MAXIMUM` and detail "Please contact customer support." Exactly $200 and exactly $20,000,000 receive normal quotes.
2. **Backend mapping**: vendor 422 `AMOUNT_ABOVE_MAXIMUM` → `VendorResult.AboveMaximum` (a domain result, not an exception) → `Outcome.REFERRED_TO_SUPPORT` with null quote fields. A `Quoted` result with **both** rate and commission zero → `NO_COMMISSION` (vendor's zero quote values are carried). Exactly one of rate/total zero is an impossible vendor response → `VendorException.INVALID_RESPONSE` (Task 5 maps it to 502 `VENDOR_ERROR`).
3. **Recording**: every outcome — including `NO_COMMISSION` and `REFERRED_TO_SUPPORT` — produces exactly one `QuoteRecord` written before the response (API-11/API-13). If recording throws, the request fails with a safe 500 and no quote is shown.
4. **Frontend result states** (UI-06/UI-07): `NO_COMMISSION` shows "No commission payable" and $0.00; `REFERRED_TO_SUPPORT` shows only "Please contact customer support" plus the inputs used — no rate or amount. The server-returned `message` field drives both texts.
5. **Tests**: calculator boundary tests at 19,999 / 20,000 / 2,000,000,000 / 2,000,000,001 cents; service mapping tests for both-zero and exactly-one-zero; transformer test for the 422 body; component tests for both result states.

## Acceptance criteria

Amounts are dollars; on the wire they are integer cents (dollars × 100).

| # | Amount | Term | Band | Expected |
|---|---|---|---|---|
| AC-06 | 199.99 | 12 | LOW | `NO_COMMISSION`, commission 0.00 |
| AC-07 | 0 | 12 | HIGH | `NO_COMMISSION` |
| AC-09 | 20,000,000.01 | 480 | HIGH | `REFERRED_TO_SUPPORT`, no quote values |

Done when AC-06, AC-07 and AC-09 pass (AC-05 at exactly $200 and AC-08 at exactly $20,000,000 must still quote).
