import { formatCents, formatRate } from './format';
import type { QuoteResponse } from './types';

/** Shows the three outcomes, using the inputs returned by the server. */
export default function QuoteResult({ quote }: { quote: QuoteResponse }) {
  if (quote.outcome === 'REFERRED_TO_SUPPORT') {
    return (
      <div className="quote-result">
        <h2>Please contact customer support</h2>
        <p>
          Based on: {formatCents(quote.loanAmount)}, {quote.loanTermInMonths} months,{' '}
          {quote.riskBand}
        </p>
      </div>
    );
  }
  if (quote.outcome === 'NO_COMMISSION') {
    return (
      <div className="quote-result">
        <h2>No commission payable</h2>
        <p>Total commission {formatCents(0)}</p>
      </div>
    );
  }
  return (
    <div className="quote-result">
      <h2>Quote generated</h2>
      <dl>
        <div>
          <dt>Total commission</dt>
          <dd>{formatCents(quote.totalCommission ?? 0)}</dd>
        </div>
        <div>
          <dt>Commission rate</dt>
          <dd>{formatRate(quote.commissionRate ?? 0)}</dd>
        </div>
        <div>
          <dt>Quote ID</dt>
          <dd>{quote.quoteId}</dd>
        </div>
      </dl>
      <p>
        Based on: {formatCents(quote.loanAmount)}, {quote.loanTermInMonths} months, {quote.riskBand}
      </p>
    </div>
  );
}
