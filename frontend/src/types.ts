export type RiskBand = 'LOW' | 'MEDIUM' | 'HIGH';

export type Outcome = 'QUOTED' | 'NO_COMMISSION' | 'REFERRED_TO_SUPPORT';

/**
 * Request body sent to the quote API. Money note: `loanAmount` carries integer cents
 * ($100 is 10000) per the agreed cents design; the form displays decimal AUD.
 */
export interface QuoteRequestBody {
  loanAmount: number;
  loanTermInMonths: number;
  riskBand: RiskBand;
  applicationId?: string;
}

/** Successful quote response. `loanAmount`/`totalCommission` are integer cents. */
export interface QuoteResponse {
  recordId: string;
  createdAt: string;
  outcome: Outcome;
  message: string | null;
  applicationId: string | null;
  loanAmount: number;
  loanTermInMonths: number;
  riskBand: RiskBand;
  currency: string;
  quoteId: string | null;
  commissionRate: number | null;
  totalCommission: number | null;
}

export interface ProblemFieldError {
  field: string;
  message: string;
}

/** RFC 9457 problem body returned by the backend. */
export interface ProblemBody {
  type?: string;
  title?: string;
  status?: number;
  detail?: string;
  code?: string;
  correlationId?: string;
  errors?: ProblemFieldError[];
}

export type QuoteError =
  | { kind: 'problem'; code: string; correlationId?: string; fieldErrors?: Record<string, string> }
  | { kind: 'timeout' }
  | { kind: 'network' }
  | { kind: 'invalid-response' };

export type QuoteState =
  | { status: 'idle' }
  | { status: 'loading' }
  | { status: 'success'; quote: QuoteResponse }
  | { status: 'error'; error: QuoteError };

export interface QuoteFormValues {
  applicationId: string;
  loanAmount: string;
  loanTermInMonths: string;
  riskBand: RiskBand | '';
}
