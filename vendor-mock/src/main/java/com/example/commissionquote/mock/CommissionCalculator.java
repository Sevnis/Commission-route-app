package com.example.commissionquote.mock;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Pure commission maths for the vendor mock, in integer cents (the wire {@code loanAmount} and
 * {@code totalCommission} fields carry cents). Below $200 (20000 cents) the rate and commission are
 * zero. Commission is amount × rate rounded HALF_UP to whole cents, which is the same as HALF_UP to
 * 2 decimal places in dollars (AC-04: $201.00 at 1.5% = 301.5 cents → 302 cents).
 */
public final class CommissionCalculator {
  /** Amounts below this many cents ($200) earn no commission. */
  public static final long NO_COMMISSION_BELOW_CENTS = 20_000L;

  /** Amounts above this many cents ($20,000,000) are referred by the vendor. */
  public static final long ABOVE_MAXIMUM_CENTS = 2_000_000_000L;

  private CommissionCalculator() {}

  /**
   * Computed commission for one loan.
   *
   * @param rate commission rate as a decimal fraction
   * @param commissionCents total commission in integer cents
   */
  public record Result(BigDecimal rate, long commissionCents) {}

  /**
   * Calculates the commission for one loan.
   *
   * @param amountCents loan amount in cents
   * @param termMonths loan term in months
   * @param riskBand LOW, MEDIUM or HIGH
   * @return rate and commission in cents
   */
  public static Result calculate(long amountCents, int termMonths, String riskBand) {
    if (amountCents < NO_COMMISSION_BELOW_CENTS) {
      return new Result(BigDecimal.ZERO, 0L);
    }
    BigDecimal rate =
        switch (riskBand) {
          case "LOW" -> new BigDecimal("0.0100");
          case "MEDIUM" -> new BigDecimal("0.0150");
          case "HIGH" -> new BigDecimal("0.0200");
          default -> throw new IllegalArgumentException("unknown riskBand");
        };
    if (termMonths > 60) {
      rate = rate.add(new BigDecimal("0.0025"));
    }
    long commission =
        BigDecimal.valueOf(amountCents)
            .multiply(rate)
            .setScale(0, RoundingMode.HALF_UP)
            .longValueExact();
    return new Result(rate, commission);
  }
}
