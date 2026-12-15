# 06 Front end

[Back to SPEC](../SPEC.md)

One page, no routing, no UI kit, no state library. Plain React state and one CSS file.

## 1. Screen

```
┌──────────────────────────────────────────────┐
│ Commission Quote                             │
│                                              │
│ Application ID (optional)                    │
│ [______________________]                     │
│ Loan amount (AUD)                            │
│ [______________________]                     │
│ Loan term (months)                           │
│ [______________________]                     │
│ 12 to 480 months (1 to 40 years)             │
│ Risk band                                    │
│ [ Select a risk band        ▾ ]              │
│                                              │
│ [ Generate Quote ]                           │
│                                              │
│ ── Result ─────────────────────────────────  │
│ Total commission        $3,125.00            │
│ Commission rate         1.25%                │
│ Quote ID                Q-0b9a6c1e-…         │
│ Based on: $250,000.00, 72 months, LOW        │
└──────────────────────────────────────────────┘
```

## 2. Files

| File | What it does |
|---|---|
| `main.tsx` | Starts React |
| `App.tsx` | Holds the current state and arranges the parts |
| `QuoteForm.tsx` | The fields and button |
| `QuoteResult.tsx` | Shows the three outcomes |
| `ErrorMessage.tsx` | Shows a failure |
| `quoteClient.ts` | The only code that calls the backend |
| `validation.ts` | Checks the form before sending |
| `format.ts` | Formats money and percentages |
| `types.ts` | Request, response and error types matching the OpenAPI file |
| `styles.css` | All styling |

Tests sit beside each file as `*.test.ts(x)`.

## 3. State

One value with four possible forms, so impossible combinations cannot happen:

```ts
type QuoteState =
  | { status: 'idle' }
  | { status: 'loading' }
  | { status: 'success'; quote: QuoteResponse }
  | { status: 'error'; error: QuoteError };
```

Submit sets `loading`, which removes any old result. The result shows the inputs returned by the server, so it cannot be mistaken for the values now in the form.

## 4. Field rules

| Field | Control | Check | Message |
|---|---|---|---|
| Application ID | text | optional; `A-Z a-z 0-9 . _ -`, up to 50 | "Use letters, numbers, dot, dash or underscore (up to 50)." |
| Loan amount | text with `inputMode="decimal"` | commas and spaces removed, then `^\d{1,12}(\.\d{1,2})?$` | "Enter an amount of 0 or more, with up to 2 decimal places." |
| Loan term | text with `inputMode="numeric"` | whole number 12 to 480 | "Enter a term from 12 to 480 months." |
| Risk band | `select` | a value chosen | "Select a risk band." |

The front end does not check the $200 or $20,000,000 limits.

A text control is used for amounts because browser number inputs handle pasted commas and scientific notation inconsistently. Server validation errors are shown on the matching fields.

## 5. Messages

| Situation | Message |
|---|---|
| `VENDOR_TIMEOUT`, `VENDOR_ERROR` | "The quote service did not respond. Please try again." |
| `VENDOR_UNAVAILABLE` | "The quote service is temporarily unavailable. Please try again in 30 seconds." |
| `VENDOR_AUTH_FAILED`, `VENDOR_REJECTED_REQUEST`, `INTERNAL_ERROR`, unknown | "Something went wrong. Please contact support." |
| No response or 15 s timeout | "Cannot reach the server. Check your connection and try again." |
| Response that is not the expected JSON | "Something went wrong. Please contact support." |

Append "Reference: {correlationId}" when there is one. The front end does not retry by itself; the backend already does.

Use `AbortSignal.timeout(15000)`.

## 6. Accessibility

- Every control has a visible `label`.
- Field errors are linked with `aria-describedby` and set `aria-invalid`.
- Loading and results are announced through a `role="status"` region that is always present in the page; errors use `role="alert"`.
- Visible focus outline; text contrast of at least 4.5:1; meaning never shown by colour alone.
- Works at 320 px width and 200% zoom.

## 7. Formatting

`Intl.NumberFormat('en-AU', { style: 'currency', currency: 'AUD' })` for money, and `style: 'percent'` with 2 to 4 decimal places for the rate (`0.0125` shows as `1.25%`).
