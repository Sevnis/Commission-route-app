import type { QuoteError } from './types';

/** Maps a quote failure to the plain-language message from spec doc 06 §5. */
export function messageForError(error: QuoteError): string {
  switch (error.kind) {
    case 'timeout':
    case 'network':
      return 'Cannot reach the server. Check your connection and try again.';
    case 'invalid-response':
      return 'Something went wrong. Please contact support.';
    case 'problem':
      switch (error.code) {
        case 'VENDOR_TIMEOUT':
        case 'VENDOR_ERROR':
          return 'The quote service did not respond. Please try again.';
        case 'VENDOR_UNAVAILABLE':
          return 'The quote service is temporarily unavailable. Please try again in 30 seconds.';
        default:
          return 'Something went wrong. Please contact support.';
      }
  }
}

/** Shows a failure with a support reference when the server supplied a correlation ID. */
export default function ErrorMessage({ error }: { error: QuoteError }) {
  const reference = error.kind === 'problem' ? error.correlationId : undefined;
  return (
    <p role="alert" className="error-message">
      {messageForError(error)}
      {reference ? ` Reference: ${reference}` : ''}
    </p>
  );
}
