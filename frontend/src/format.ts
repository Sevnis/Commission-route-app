const moneyFormatter = new Intl.NumberFormat('en-AU', {
  style: 'currency',
  currency: 'AUD',
});

const percentFormatter = new Intl.NumberFormat('en-AU', {
  style: 'percent',
  minimumFractionDigits: 2,
  maximumFractionDigits: 4,
});

/** Formats an integer-cents amount as AUD, e.g. 312500 -> "$3,125.00". */
export function formatCents(cents: number): string {
  return moneyFormatter.format(cents / 100);
}

/** Formats a decimal fraction as a percentage, e.g. 0.0125 -> "1.25%". */
export function formatRate(rate: number): string {
  return percentFormatter.format(rate);
}

/**
 * Converts a dollar string to integer cents without floating point. Commas and spaces are
 * removed first. Returns null unless the cleaned value matches up to 12 whole digits with at
 * most 2 decimal places.
 */
export function dollarsToCents(input: string): number | null {
  const cleaned = input.replace(/[\s,]/g, '');
  if (!/^\d{1,12}(\.\d{1,2})?$/.test(cleaned)) {
    return null;
  }
  const dot = cleaned.indexOf('.');
  if (dot === -1) {
    return Number(cleaned) * 100;
  }
  const whole = cleaned.slice(0, dot);
  const fraction = cleaned.slice(dot + 1).padEnd(2, '0');
  return Number(whole) * 100 + Number(fraction);
}
