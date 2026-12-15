package com.example.commissionquote.domain;

import java.math.BigDecimal;

/**
 * Result of a successful vendor call. Money is integer cents (wire field {@code totalCommission});
 * the rate is a decimal fraction.
 */
public sealed interface VendorResult {

  /**
   * The vendor produced a quote.
   *
   * @param quoteId vendor quote ID
   * @param commissionRate commission rate as a decimal fraction
   * @param totalCommissionCents total commission in integer cents
   */
  record Quoted(String quoteId, BigDecimal commissionRate, long totalCommissionCents)
      implements VendorResult {}

  /** The vendor referred the request to support (amount above its maximum). */
  record AboveMaximum() implements VendorResult {}
}
