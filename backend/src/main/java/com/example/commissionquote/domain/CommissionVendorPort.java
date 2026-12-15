package com.example.commissionquote.domain;

/** Port to the commission vendor. Implementations handle retries and the circuit breaker. */
public interface CommissionVendorPort {

  /**
   * Requests a commission quote.
   *
   * @param request the validated quote request (application ID is not sent to the vendor)
   * @param context correlation ID and record ID for this call
   * @return the vendor result
   * @throws VendorException on any vendor failure, including an open circuit breaker
   */
  VendorResult requestQuote(QuoteRequest request, CallContext context);
}
