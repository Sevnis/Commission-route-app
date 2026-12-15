import type { ProblemBody, QuoteError, QuoteRequestBody, QuoteResponse } from './types';
import { mapServerErrors } from './validation';

const OUTCOMES: ReadonlySet<string> = new Set(['QUOTED', 'NO_COMMISSION', 'REFERRED_TO_SUPPORT']);

function isQuoteResponse(data: unknown): data is QuoteResponse {
  return (
    typeof data === 'object' &&
    data !== null &&
    'outcome' in data &&
    OUTCOMES.has(String(data.outcome))
  );
}

/**
 * The only code that calls the backend. Throws a {@link QuoteError} describing the failure:
 * a parsed problem (stable code + correlation ID), a timeout, a network failure, or an
 * unexpected response shape. The browser gives up after 15 seconds.
 */
export async function submitQuote(body: QuoteRequestBody): Promise<QuoteResponse> {
  let response: Response;
  try {
    response = await fetch('/api/v1/quotes', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(body),
      signal: AbortSignal.timeout(15000),
    });
  } catch (error) {
    if (error instanceof DOMException && error.name === 'TimeoutError') {
      throw { kind: 'timeout' } satisfies QuoteError;
    }
    throw { kind: 'network' } satisfies QuoteError;
  }

  let data: unknown;
  try {
    data = await response.json();
  } catch {
    throw { kind: 'invalid-response' } satisfies QuoteError;
  }

  if (!response.ok) {
    const problem = data as ProblemBody;
    throw {
      kind: 'problem',
      code: problem.code ?? 'UNKNOWN',
      correlationId: problem.correlationId,
      fieldErrors: problem.errors ? mapServerErrors(problem.errors) : undefined,
    } satisfies QuoteError;
  }

  if (!isQuoteResponse(data)) {
    throw { kind: 'invalid-response' } satisfies QuoteError;
  }
  return data;
}
