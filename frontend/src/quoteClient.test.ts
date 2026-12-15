import { afterEach, describe, expect, it, vi } from 'vitest';
import { submitQuote } from './quoteClient';
import type { QuoteError, QuoteRequestBody } from './types';

const body: QuoteRequestBody = {
  loanAmount: 25000000,
  loanTermInMonths: 72,
  riskBand: 'LOW',
};

const quoted = {
  recordId: '7f3c2a9e-5d41-4b8a-9c1e-2a6f0d9b4e11',
  createdAt: '2026-12-13T04:00:00Z',
  outcome: 'QUOTED',
  message: null,
  applicationId: null,
  loanAmount: 25000000,
  loanTermInMonths: 72,
  riskBand: 'LOW',
  currency: 'AUD',
  quoteId: 'Q-1',
  commissionRate: 0.0125,
  totalCommission: 312500,
};

function jsonResponse(ok: boolean, payload: unknown): Response {
  return {
    ok,
    status: ok ? 200 : 500,
    json: () => Promise.resolve(payload),
  } as Response;
}

async function catchError(promise: Promise<unknown>): Promise<QuoteError> {
  try {
    await promise;
  } catch (error) {
    return error as QuoteError;
  }
  throw new Error('expected the promise to reject');
}

afterEach(() => {
  vi.unstubAllGlobals();
  vi.restoreAllMocks();
});

describe('submitQuote', () => {
  it('posts the exact body and returns the quote', async () => {
    const fetchMock = vi.fn().mockResolvedValue(jsonResponse(true, quoted));
    vi.stubGlobal('fetch', fetchMock);

    await expect(submitQuote(body)).resolves.toEqual(quoted);

    expect(fetchMock).toHaveBeenCalledTimes(1);
    const [url, init] = fetchMock.mock.calls[0] as unknown as [string, RequestInit];
    expect(url).toBe('/api/v1/quotes');
    expect(init.method).toBe('POST');
    expect(init.body).toBe(
      JSON.stringify({
        loanAmount: 25000000,
        loanTermInMonths: 72,
        riskBand: 'LOW',
      }),
    );
    expect(init.signal).toBeInstanceOf(AbortSignal);
  });

  it('includes applicationId when supplied', async () => {
    const fetchMock = vi.fn().mockResolvedValue(jsonResponse(true, quoted));
    vi.stubGlobal('fetch', fetchMock);
    await submitQuote({ ...body, applicationId: 'APP-1' });
    const init = (fetchMock.mock.calls[0] as unknown as [string, RequestInit])[1];
    expect(init.body).toContain('"applicationId":"APP-1"');
  });

  it('maps problem bodies to a problem error with field errors', async () => {
    vi.stubGlobal(
      'fetch',
      vi.fn().mockResolvedValue(
        jsonResponse(false, {
          code: 'VALIDATION_FAILED',
          correlationId: 'corr-12345678',
          errors: [
            { field: 'loanAmount', message: 'must be at least 0' },
            { field: 'somethingElse', message: 'ignored' },
          ],
        }),
      ),
    );
    await expect(catchError(submitQuote(body))).resolves.toEqual({
      kind: 'problem',
      code: 'VALIDATION_FAILED',
      correlationId: 'corr-12345678',
      fieldErrors: { loanAmount: 'must be at least 0' },
    });
  });

  it('maps code-less problem bodies to UNKNOWN without field errors', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(jsonResponse(false, { detail: 'nope' })));
    await expect(catchError(submitQuote(body))).resolves.toEqual({
      kind: 'problem',
      code: 'UNKNOWN',
      correlationId: undefined,
      fieldErrors: undefined,
    });
  });

  it('maps non-JSON responses to invalid-response', async () => {
    vi.stubGlobal(
      'fetch',
      vi.fn().mockResolvedValue({
        ok: false,
        status: 500,
        json: () => Promise.reject(new SyntaxError('Unexpected token')),
      } as Response),
    );
    await expect(catchError(submitQuote(body))).resolves.toEqual({
      kind: 'invalid-response',
    });
  });

  it('maps successful responses with the wrong shape to invalid-response', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(jsonResponse(true, { hello: 'world' })));
    await expect(catchError(submitQuote(body))).resolves.toEqual({
      kind: 'invalid-response',
    });
  });

  it('maps timeouts to timeout', async () => {
    vi.stubGlobal(
      'fetch',
      vi.fn().mockRejectedValue(new DOMException('timed out', 'TimeoutError')),
    );
    await expect(catchError(submitQuote(body))).resolves.toEqual({
      kind: 'timeout',
    });
  });

  it('maps other fetch failures to network', async () => {
    vi.stubGlobal('fetch', vi.fn().mockRejectedValue(new TypeError('Failed to fetch')));
    await expect(catchError(submitQuote(body))).resolves.toEqual({
      kind: 'network',
    });
  });
});
