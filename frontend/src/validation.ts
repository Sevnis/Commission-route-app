import { dollarsToCents } from './format';
import type { ProblemFieldError, QuoteFormValues } from './types';

export const FIELD_ORDER = ['applicationId', 'loanAmount', 'loanTermInMonths', 'riskBand'] as const;

export type FieldName = (typeof FIELD_ORDER)[number];

export type FieldErrors = Partial<Record<FieldName, string>>;

/** Checks the form before sending (spec doc 06 §4 rules and messages). */
export function validateForm(values: QuoteFormValues): FieldErrors {
  const errors: FieldErrors = {};
  if (values.applicationId !== '' && !/^[A-Za-z0-9._-]{1,50}$/.test(values.applicationId)) {
    errors.applicationId = 'Use letters, numbers, dot, dash or underscore (up to 50).';
  }
  if (dollarsToCents(values.loanAmount) === null) {
    errors.loanAmount = 'Enter an amount of 0 or more, with up to 2 decimal places.';
  }
  const term = values.loanTermInMonths.trim();
  if (!/^\d+$/.test(term) || Number(term) < 12 || Number(term) > 480) {
    errors.loanTermInMonths = 'Enter a term from 12 to 480 months.';
  }
  if (values.riskBand === '') {
    errors.riskBand = 'Select a risk band.';
  }
  return errors;
}

/** Returns the first invalid field in display order, if any. */
export function firstInvalidField(errors: FieldErrors): FieldName | undefined {
  return FIELD_ORDER.find((field) => errors[field] !== undefined);
}

/** Maps server validation errors onto form fields; unknown fields are dropped. */
export function mapServerErrors(serverErrors: ProblemFieldError[]): FieldErrors {
  const mapped: FieldErrors = {};
  for (const serverError of serverErrors) {
    if ((FIELD_ORDER as readonly string[]).includes(serverError.field)) {
      mapped[serverError.field as FieldName] = serverError.message;
    }
  }
  return mapped;
}
