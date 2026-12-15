import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it, vi } from 'vitest';
import App from './App';
import type { QuoteResponse } from './types';

function quoteFixture(overrides: Partial<QuoteResponse>): QuoteResponse {
  return {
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
    ...overrides,
  };
}

function jsonResponse(ok: boolean, status: number, payload: unknown): Response {
  return {
    ok,
    status,
    json: () => Promise.resolve(payload),
  } as Response;
}

function lastInit(fetchMock: ReturnType<typeof vi.fn>): RequestInit {
  const call = fetchMock.mock.calls[0] as unknown as [string, RequestInit] | undefined;
  if (!call) {
    throw new Error('fetch was not called');
  }
  return call[1];
}

async function fillValidForm(user: ReturnType<typeof userEvent.setup>) {
  await user.type(screen.getByLabelText('Loan amount (AUD)'), '250000.00');
  await user.type(screen.getByLabelText('Loan term (months)'), '72');
  await user.selectOptions(screen.getByLabelText('Risk band'), 'LOW');
}

afterEach(() => {
  vi.unstubAllGlobals();
  vi.restoreAllMocks();
});

describe('App', () => {
  it('renders the form with no default risk band', () => {
    render(<App />);
    expect(screen.getByLabelText('Risk band')).toHaveValue('');
    expect(screen.getByText('12 to 480 months (1 to 40 years)')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Generate Quote' })).toBeInTheDocument();
    expect(screen.getByRole('status')).toBeInTheDocument();
  });

  it('shows field errors, focuses the first invalid field, and sends nothing on empty submit', async () => {
    const fetchMock = vi.fn();
    vi.stubGlobal('fetch', fetchMock);
    const user = userEvent.setup();
    render(<App />);

    await user.click(screen.getByRole('button', { name: 'Generate Quote' }));

    expect(
      screen.getByText('Enter an amount of 0 or more, with up to 2 decimal places.'),
    ).toBeInTheDocument();
    expect(screen.getByText('Enter a term from 12 to 480 months.')).toBeInTheDocument();
    expect(screen.getByText('Select a risk band.')).toBeInTheDocument();
    expect(screen.getByLabelText('Loan amount (AUD)')).toHaveFocus();
    expect(fetchMock).not.toHaveBeenCalled();
  });

  it('focuses the application ID field when it is the invalid one', async () => {
    const fetchMock = vi.fn();
    vi.stubGlobal('fetch', fetchMock);
    const user = userEvent.setup();
    render(<App />);
    await user.type(screen.getByLabelText('Application ID (optional)'), 'APP 1');

    await user.click(screen.getByRole('button', { name: 'Generate Quote' }));

    expect(
      screen.getByText('Use letters, numbers, dot, dash or underscore (up to 50).'),
    ).toBeInTheDocument();
    expect(screen.getByLabelText('Application ID (optional)')).toHaveFocus();
    expect(fetchMock).not.toHaveBeenCalled();
  });

  it('submits integer cents and shows the QUOTED result', async () => {
    const fetchMock = vi.fn().mockResolvedValue(jsonResponse(true, 200, quoteFixture({})));
    vi.stubGlobal('fetch', fetchMock);
    const user = userEvent.setup();
    render(<App />);
    await fillValidForm(user);

    await user.click(screen.getByRole('button', { name: 'Generate Quote' }));

    expect(await screen.findByText('Quote generated')).toBeInTheDocument();
    expect(screen.getByText('$3,125.00')).toBeInTheDocument();
    expect(screen.getByText('1.25%')).toBeInTheDocument();
    expect(screen.getByText('Q-1')).toBeInTheDocument();
    expect(screen.getByText('Based on: $250,000.00, 72 months, LOW')).toBeInTheDocument();
    expect(JSON.parse(String(lastInit(fetchMock).body))).toEqual({
      loanAmount: 25000000,
      loanTermInMonths: 72,
      riskBand: 'LOW',
    });
    // Form values are retained after success.
    expect(screen.getByLabelText('Loan amount (AUD)')).toHaveValue('250000.00');
  });

  it('includes the application ID when supplied', async () => {
    const fetchMock = vi
      .fn()
      .mockResolvedValue(jsonResponse(true, 200, quoteFixture({ applicationId: 'APP-9' })));
    vi.stubGlobal('fetch', fetchMock);
    const user = userEvent.setup();
    render(<App />);
    await user.type(screen.getByLabelText('Application ID (optional)'), 'APP-9');
    await fillValidForm(user);

    await user.click(screen.getByRole('button', { name: 'Generate Quote' }));

    expect(await screen.findByText('Quote generated')).toBeInTheDocument();
    expect(JSON.parse(String(lastInit(fetchMock).body))).toMatchObject({
      applicationId: 'APP-9',
    });
  });

  it('submits when Enter is pressed in the form', async () => {
    const fetchMock = vi.fn().mockResolvedValue(jsonResponse(true, 200, quoteFixture({})));
    vi.stubGlobal('fetch', fetchMock);
    const user = userEvent.setup();
    render(<App />);
    await fillValidForm(user);
    await user.click(screen.getByLabelText('Loan amount (AUD)'));

    await user.keyboard('{Enter}');

    expect(await screen.findByText('Quote generated')).toBeInTheDocument();
  });

  it('disables the button and announces loading while a request runs', async () => {
    let resolveFetch: (response: Response) => void = () => undefined;
    const fetchMock = vi.fn().mockImplementation(
      () =>
        new Promise<Response>((resolve) => {
          resolveFetch = resolve;
        }),
    );
    vi.stubGlobal('fetch', fetchMock);
    const user = userEvent.setup();
    render(<App />);
    await fillValidForm(user);

    await user.click(screen.getByRole('button', { name: 'Generate Quote' }));

    expect(screen.getByRole('button', { name: 'Generating…' })).toBeDisabled();
    expect(screen.getByRole('status')).toHaveTextContent('Generating quote…');

    resolveFetch(jsonResponse(true, 200, quoteFixture({})));
    expect(await screen.findByText('Quote generated')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Generate Quote' })).not.toBeDisabled();
  });

  it('shows NO_COMMISSION and REFERRED outcomes', async () => {
    const noCommission = vi
      .fn()
      .mockResolvedValue(
        jsonResponse(
          true,
          200,
          quoteFixture({ outcome: 'NO_COMMISSION', commissionRate: 0, totalCommission: 0 }),
        ),
      );
    vi.stubGlobal('fetch', noCommission);
    const user = userEvent.setup();
    const first = render(<App />);
    await fillValidForm(user);
    await user.click(screen.getByRole('button', { name: 'Generate Quote' }));
    expect(await screen.findByText('No commission payable')).toBeInTheDocument();
    expect(screen.getByText('Total commission $0.00')).toBeInTheDocument();
    first.unmount();

    const referred = vi.fn().mockResolvedValue(
      jsonResponse(
        true,
        200,
        quoteFixture({
          outcome: 'REFERRED_TO_SUPPORT',
          quoteId: null,
          commissionRate: null,
          totalCommission: null,
        }),
      ),
    );
    vi.stubGlobal('fetch', referred);
    render(<App />);
    await fillValidForm(user);
    await user.click(screen.getByRole('button', { name: 'Generate Quote' }));
    expect(await screen.findByText('Please contact customer support')).toBeInTheDocument();
    expect(screen.queryByText('Total commission')).not.toBeInTheDocument();
  });

  it('maps server validation errors onto fields and focuses the first', async () => {
    const fetchMock = vi.fn().mockResolvedValue(
      jsonResponse(false, 400, {
        code: 'VALIDATION_FAILED',
        correlationId: 'corr-9',
        errors: [{ field: 'loanAmount', message: 'must be at least 0' }],
      }),
    );
    vi.stubGlobal('fetch', fetchMock);
    const user = userEvent.setup();
    render(<App />);
    await fillValidForm(user);

    await user.click(screen.getByRole('button', { name: 'Generate Quote' }));

    expect(await screen.findByText('must be at least 0')).toBeInTheDocument();
    expect(screen.getByLabelText('Loan amount (AUD)')).toHaveFocus();
    expect(screen.queryByRole('alert')).not.toBeInTheDocument();
  });

  it('shows a generic alert when server field errors do not map to fields', async () => {
    const fetchMock = vi.fn().mockResolvedValue(
      jsonResponse(false, 400, {
        code: 'VALIDATION_FAILED',
        correlationId: 'corr-10',
        errors: [{ field: 'unknownField', message: 'nope' }],
      }),
    );
    vi.stubGlobal('fetch', fetchMock);
    const user = userEvent.setup();
    render(<App />);
    await fillValidForm(user);

    await user.click(screen.getByRole('button', { name: 'Generate Quote' }));

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Something went wrong. Please contact support. Reference: corr-10',
    );
  });

  it('shows the vendor timeout message with the correlation reference', async () => {
    const fetchMock = vi.fn().mockResolvedValue(
      jsonResponse(false, 504, {
        code: 'VENDOR_TIMEOUT',
        correlationId: 'corr-11',
      }),
    );
    vi.stubGlobal('fetch', fetchMock);
    const user = userEvent.setup();
    render(<App />);
    await fillValidForm(user);

    await user.click(screen.getByRole('button', { name: 'Generate Quote' }));

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'The quote service did not respond. Please try again. Reference: corr-11',
    );
  });

  it('shows cannot-reach message when fetch fails', async () => {
    const fetchMock = vi.fn().mockRejectedValue(new TypeError('Failed to fetch'));
    vi.stubGlobal('fetch', fetchMock);
    const user = userEvent.setup();
    render(<App />);
    await fillValidForm(user);

    await user.click(screen.getByRole('button', { name: 'Generate Quote' }));

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Cannot reach the server. Check your connection and try again.',
    );
    // Values are kept after failure.
    expect(screen.getByLabelText('Loan amount (AUD)')).toHaveValue('250000.00');
  });

  it('removes a previous result when a new request starts', async () => {
    const fetchMock = vi.fn().mockResolvedValue(jsonResponse(true, 200, quoteFixture({})));
    vi.stubGlobal('fetch', fetchMock);
    const user = userEvent.setup();
    render(<App />);
    await fillValidForm(user);
    await user.click(screen.getByRole('button', { name: 'Generate Quote' }));
    expect(await screen.findByText('Quote generated')).toBeInTheDocument();

    await user.clear(screen.getByLabelText('Loan amount (AUD)'));
    await user.click(screen.getByRole('button', { name: 'Generate Quote' }));

    await waitFor(() => {
      expect(screen.queryByText('Quote generated')).not.toBeInTheDocument();
    });
    expect(
      screen.getByText('Enter an amount of 0 or more, with up to 2 decimal places.'),
    ).toBeInTheDocument();
  });
});
