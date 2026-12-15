import type { FormEvent } from 'react';
import type { FieldErrors, FieldName } from './validation';
import type { QuoteFormValues, RiskBand } from './types';

interface QuoteFormProps {
  values: QuoteFormValues;
  errors: FieldErrors;
  busy: boolean;
  onChange: (values: QuoteFormValues) => void;
  onSubmit: () => void;
  registerField: (name: FieldName, element: HTMLElement | null) => void;
}

function errorText(errors: FieldErrors, name: FieldName) {
  const message = errors[name];
  return message ? (
    <p id={`${name}-error`} className="field-error">
      {message}
    </p>
  ) : null;
}

/** The quote form: application ID, loan amount, term, risk band, and the submit button. */
export default function QuoteForm({
  values,
  errors,
  busy,
  onChange,
  onSubmit,
  registerField,
}: QuoteFormProps) {
  function handleSubmit(event: FormEvent) {
    event.preventDefault();
    onSubmit();
  }

  function setField<K extends keyof QuoteFormValues>(field: K, value: QuoteFormValues[K]) {
    onChange({ ...values, [field]: value });
  }

  return (
    <form onSubmit={handleSubmit} noValidate>
      <div className="field">
        <label htmlFor="applicationId">Application ID (optional)</label>
        <input
          id="applicationId"
          type="text"
          value={values.applicationId}
          aria-invalid={errors.applicationId !== undefined}
          aria-describedby={errors.applicationId ? 'applicationId-error' : undefined}
          ref={(element) => registerField('applicationId', element)}
          onChange={(event) => setField('applicationId', event.target.value)}
        />
        {errorText(errors, 'applicationId')}
      </div>

      <div className="field">
        <label htmlFor="loanAmount">Loan amount (AUD)</label>
        <input
          id="loanAmount"
          type="text"
          inputMode="decimal"
          placeholder="e.g. 250000.00"
          value={values.loanAmount}
          aria-invalid={errors.loanAmount !== undefined}
          aria-describedby={errors.loanAmount ? 'loanAmount-error' : undefined}
          ref={(element) => registerField('loanAmount', element)}
          onChange={(event) => setField('loanAmount', event.target.value)}
        />
        {errorText(errors, 'loanAmount')}
      </div>

      <div className="field">
        <label htmlFor="loanTermInMonths">Loan term (months)</label>
        <input
          id="loanTermInMonths"
          type="text"
          inputMode="numeric"
          value={values.loanTermInMonths}
          aria-invalid={errors.loanTermInMonths !== undefined}
          aria-describedby={
            errors.loanTermInMonths
              ? 'loanTermInMonths-hint loanTermInMonths-error'
              : 'loanTermInMonths-hint'
          }
          ref={(element) => registerField('loanTermInMonths', element)}
          onChange={(event) => setField('loanTermInMonths', event.target.value)}
        />
        <p id="loanTermInMonths-hint" className="hint">
          12 to 480 months (1 to 40 years)
        </p>
        {errorText(errors, 'loanTermInMonths')}
      </div>

      <div className="field">
        <label htmlFor="riskBand">Risk band</label>
        <select
          id="riskBand"
          value={values.riskBand}
          aria-invalid={errors.riskBand !== undefined}
          aria-describedby={errors.riskBand ? 'riskBand-error' : undefined}
          ref={(element) => registerField('riskBand', element)}
          onChange={(event) => setField('riskBand', event.target.value as RiskBand | '')}
        >
          <option value="">Select a risk band</option>
          <option value="LOW">Low</option>
          <option value="MEDIUM">Medium</option>
          <option value="HIGH">High</option>
        </select>
        {errorText(errors, 'riskBand')}
      </div>

      <button type="submit" disabled={busy} className="submit-button">
        {busy ? 'Generating…' : 'Generate Quote'}
      </button>
    </form>
  );
}
