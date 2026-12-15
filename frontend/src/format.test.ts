import { describe, expect, it } from 'vitest';
import { dollarsToCents, formatCents, formatRate } from './format';

describe('dollarsToCents', () => {
  it.each([
    ['0', 0],
    ['0.1', 10],
    ['0.10', 10],
    ['102', 10200],
    ['102.5', 10250],
    ['102.50', 10250],
    ['1,234.5', 123450],
    [' 250 000.00 ', 25000000],
    ['999999999999.99', 99999999999999],
  ])('%s -> %i cents', (input, expected) => {
    expect(dollarsToCents(input)).toBe(expected);
  });

  it.each(['', ' ', 'abc', '-1', '1.005', '1.', '.5', '1234567890123', '1e3', '12a'])(
    '%s is invalid',
    (input) => {
      expect(dollarsToCents(input)).toBeNull();
    },
  );
});

describe('formatCents', () => {
  it('formats zero and grouped amounts', () => {
    expect(formatCents(0)).toBe('$0.00');
    expect(formatCents(312500)).toBe('$3,125.00');
    expect(formatCents(25000000)).toBe('$250,000.00');
  });
});

describe('formatRate', () => {
  it('formats fractions as percentages with 2 to 4 decimals', () => {
    expect(formatRate(0.0125)).toBe('1.25%');
    expect(formatRate(0.01)).toBe('1.00%');
    expect(formatRate(0)).toBe('0.00%');
    expect(formatRate(0.0225)).toBe('2.25%');
  });
});
