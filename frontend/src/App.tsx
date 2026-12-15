import { useRef, useState } from 'react';
import ErrorMessage from './ErrorMessage';
import { dollarsToCents } from './format';
import QuoteForm from './QuoteForm';
import QuoteResult from './QuoteResult';
import { submitQuote } from './quoteClient';
import type { FieldErrors, FieldName } from './validation';
import { firstInvalidField, validateForm } from './validation';
import type { QuoteError, QuoteFormValues, QuoteRequestBody, QuoteState, RiskBand } from './types';

// One page, plain React state only - deliberate, per spec (no UI/state libraries).
export default function App() {
  const [values, setValues] = useState<QuoteFormValues>({
    applicationId: '',
    loanAmount: '',
    loanTermInMonths: '',
    riskBand: '',
  });
  const [fieldErrors, setFieldErrors] = useState<FieldErrors>({});
  const [quoteState, setQuoteState] = useState<QuoteState>({ status: 'idle' });
  const fieldRefs = useRef<Partial<Record<FieldName, HTMLElement | null>>>({});

  function registerField(name: FieldName, element: HTMLElement | null) {
    fieldRefs.current[name] = element;
  }

  function focusFirstInvalid(errors: FieldErrors) {
    // Only called with a non-empty error set whose fields are all registered.
    const field = firstInvalidField(errors) as FieldName;
    fieldRefs.current[field]!.focus();
  }

  async function handleSubmit() {
    const errors = validateForm(values);
    if (firstInvalidField(errors)) {
      setFieldErrors(errors);
      setQuoteState({ status: 'idle' });
      focusFirstInvalid(errors);
      return;
    }
    setFieldErrors({});
    setQuoteState({ status: 'loading' });

    const body: QuoteRequestBody = {
      loanAmount: dollarsToCents(values.loanAmount) as number,
      loanTermInMonths: Number(values.loanTermInMonths.trim()),
      riskBand: values.riskBand as RiskBand,
    };
    if (values.applicationId !== '') {
      body.applicationId = values.applicationId;
    }

    try {
      const quote = await submitQuote(body);
      setQuoteState({ status: 'success', quote });
    } catch (caught) {
      const error = caught as QuoteError;
      if (
        error.kind === 'problem' &&
        error.code === 'VALIDATION_FAILED' &&
        error.fieldErrors &&
        Object.keys(error.fieldErrors).length > 0
      ) {
        const mapped = error.fieldErrors as FieldErrors;
        setFieldErrors(mapped);
        setQuoteState({ status: 'idle' });
        focusFirstInvalid(mapped);
        return;
      }
      setQuoteState({ status: 'error', error });
    }
  }

  return (
    <main className="page">
      <h1>Commission Quote</h1>
      <QuoteForm
        values={values}
        errors={fieldErrors}
        busy={quoteState.status === 'loading'}
        onChange={setValues}
        onSubmit={() => {
          void handleSubmit();
        }}
        registerField={registerField}
      />
      <div role="status" aria-live="polite" className="status-region">
        {quoteState.status === 'loading' && <p>Generating quote…</p>}
        {quoteState.status === 'success' && <QuoteResult quote={quoteState.quote} />}
      </div>
      {quoteState.status === 'error' && <ErrorMessage error={quoteState.error} />}
    </main>
  );
}
