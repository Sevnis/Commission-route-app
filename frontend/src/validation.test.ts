import { describe, expect, it } from 'vitest';
import type { QuoteFormValues } from './types';
import { firstInvalidField, mapServerErrors, validateForm } from './validation';

const valid: QuoteFormValues = {
  applicationId: '',
  loanAmount: '250000.00',
  loanTermInMonths: '72',
  riskBand: 'LOW',
};

describe('validateForm', () => {
  it('accepts a valid form', () => {
    expect(validateForm(valid)).toEqual({});
    expect(validateForm({ ...valid, applicationId: 'APP-10482_x.y' })).toEqual({});
  });

  it('rejects bad application IDs', () => {
    for (const applicationId of ['APP 1', 'APP/1', 'a'.repeat(51), ' APP-1']) {
      expect(validateForm({ ...valid, applicationId })).toEqual({
        applicationId: 'Use letters, numbers, dot, dash or underscore (up to 50).',
      });
    }
  });

  it('rejects bad amounts', () => {
    for (const loanAmount of ['', '-1', '1.005', 'abc', '1234567890123']) {
      expect(validateForm({ ...valid, loanAmount })).toEqual({
        loanAmount: 'Enter an amount of 0 or more, with up to 2 decimal places.',
      });
    }
  });

  it('accepts zero amount', () => {
    expect(validateForm({ ...valid, loanAmount: '0.00' })).toEqual({});
  });

  it('rejects bad terms', () => {
    for (const loanTermInMonths of ['', 'abc', '36.5', '11', '481', '-12']) {
      expect(validateForm({ ...valid, loanTermInMonths })).toEqual({
        loanTermInMonths: 'Enter a term from 12 to 480 months.',
      });
    }
  });

  it('accepts boundary terms with surrounding spaces', () => {
    expect(validateForm({ ...valid, loanTermInMonths: ' 12 ' })).toEqual({});
    expect(validateForm({ ...valid, loanTermInMonths: '480' })).toEqual({});
  });

  it('requires a risk band', () => {
    expect(validateForm({ ...valid, riskBand: '' })).toEqual({
      riskBand: 'Select a risk band.',
    });
  });
});

describe('firstInvalidField', () => {
  it('returns fields in display order', () => {
    expect(firstInvalidField({ riskBand: 'x', loanAmount: 'y' })).toBe('loanAmount');
    expect(firstInvalidField({ riskBand: 'x' })).toBe('riskBand');
    expect(firstInvalidField({})).toBeUndefined();
  });
});

describe('mapServerErrors', () => {
  it('maps known fields and drops unknown ones', () => {
    expect(
      mapServerErrors([
        { field: 'loanAmount', message: 'bad amount' },
        { field: 'body', message: 'nope' },
        { field: 'riskBand', message: 'bad risk' },
      ]),
    ).toEqual({ loanAmount: 'bad amount', riskBand: 'bad risk' });
    expect(mapServerErrors([])).toEqual({});
  });
});
