import { render, screen } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import ErrorMessage, { messageForError } from './ErrorMessage';
import type { QuoteError } from './types';

describe('messageForError', () => {
  it.each([
    [{ kind: 'timeout' }, 'Cannot reach the server. Check your connection and try again.'],
    [{ kind: 'network' }, 'Cannot reach the server. Check your connection and try again.'],
    [{ kind: 'invalid-response' }, 'Something went wrong. Please contact support.'],
    [
      { kind: 'problem', code: 'VENDOR_TIMEOUT' },
      'The quote service did not respond. Please try again.',
    ],
    [
      { kind: 'problem', code: 'VENDOR_ERROR' },
      'The quote service did not respond. Please try again.',
    ],
    [
      { kind: 'problem', code: 'VENDOR_UNAVAILABLE' },
      'The quote service is temporarily unavailable. Please try again in 30 seconds.',
    ],
    [{ kind: 'problem', code: 'INTERNAL_ERROR' }, 'Something went wrong. Please contact support.'],
    [{ kind: 'problem', code: 'WHATEVER' }, 'Something went wrong. Please contact support.'],
  ] as [QuoteError, string][])('%j -> %s', (error, expected) => {
    expect(messageForError(error)).toBe(expected);
  });
});

describe('ErrorMessage', () => {
  it('shows the message with a support reference when present', () => {
    render(
      <ErrorMessage error={{ kind: 'problem', code: 'VENDOR_ERROR', correlationId: 'corr-1' }} />,
    );
    expect(screen.getByRole('alert')).toHaveTextContent(
      'The quote service did not respond. Please try again. Reference: corr-1',
    );
  });

  it('omits the reference when absent', () => {
    render(<ErrorMessage error={{ kind: 'timeout' }} />);
    expect(screen.getByRole('alert')).toHaveTextContent(
      'Cannot reach the server. Check your connection and try again.',
    );
    expect(screen.getByRole('alert')).not.toHaveTextContent('Reference:');
  });
});
