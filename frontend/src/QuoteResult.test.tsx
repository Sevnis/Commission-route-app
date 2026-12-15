import { render, screen } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import QuoteResult from './QuoteResult';
import type { QuoteResponse } from './types';

const base: QuoteResponse = {
  recordId: '7f3c2a9e-5d41-4b8a-9c1e-2a6f0d9b4e11',
  createdAt: '2026-12-13T04:00:00Z',
  outcome: 'QUOTED',
  message: null,
  applicationId: 'APP-1',
  loanAmount: 25000000,
  loanTermInMonths: 72,
  riskBand: 'LOW',
  currency: 'AUD',
  quoteId: 'Q-1',
  commissionRate: 0.0125,
  totalCommission: 312500,
};

describe('QuoteResult', () => {
  it('shows rate, commission, quote ID and server inputs for QUOTED', () => {
    render(<QuoteResult quote={base} />);
    expect(screen.getByText('Total commission')).toBeInTheDocument();
    expect(screen.getByText('$3,125.00')).toBeInTheDocument();
    expect(screen.getByText('1.25%')).toBeInTheDocument();
    expect(screen.getByText('Q-1')).toBeInTheDocument();
    expect(screen.getByText('Based on: $250,000.00, 72 months, LOW')).toBeInTheDocument();
  });

  it('renders zero values when a QUOTED quote has null rate and total', () => {
    render(<QuoteResult quote={{ ...base, commissionRate: null, totalCommission: null }} />);
    expect(screen.getByText('$0.00')).toBeInTheDocument();
    expect(screen.getByText('0.00%')).toBeInTheDocument();
  });

  it('shows no commission payable and $0.00 for NO_COMMISSION', () => {
    render(
      <QuoteResult
        quote={{
          ...base,
          outcome: 'NO_COMMISSION',
          commissionRate: 0,
          totalCommission: 0,
        }}
      />,
    );
    expect(screen.getByText('No commission payable')).toBeInTheDocument();
    expect(screen.getByText('Total commission $0.00')).toBeInTheDocument();
  });

  it('shows only the support message and inputs for REFERRED_TO_SUPPORT', () => {
    const { container } = render(
      <QuoteResult
        quote={{
          ...base,
          outcome: 'REFERRED_TO_SUPPORT',
          quoteId: null,
          commissionRate: null,
          totalCommission: null,
        }}
      />,
    );
    expect(screen.getByText('Please contact customer support')).toBeInTheDocument();
    expect(screen.getByText('Based on: $250,000.00, 72 months, LOW')).toBeInTheDocument();
    expect(container.textContent).not.toContain('Q-1');
    expect(container.textContent).not.toContain('Total commission');
    expect(container.textContent).not.toContain('%');
  });
});
