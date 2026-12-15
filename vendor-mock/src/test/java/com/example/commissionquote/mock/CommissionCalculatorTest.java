package com.example.commissionquote.mock;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class CommissionCalculatorTest {

  private static void assertRate(String expected, BigDecimal actual) {
    assertEquals(
        0,
        new BigDecimal(expected).compareTo(actual),
        "expected rate " + expected + " got " + actual);
  }

  @Test
  void belowMinimumEarnsNothing() {
    var result = CommissionCalculator.calculate(19_999L, 12, "LOW");
    assertEquals(0, result.rate().signum());
    assertEquals(0L, result.commissionCents());
  }

  @Test
  void atMinimumEarnsCommission() {
    var result = CommissionCalculator.calculate(20_000L, 12, "LOW");
    assertRate("0.0100", result.rate());
    assertEquals("0.0100", result.rate().toPlainString());
    assertEquals(200L, result.commissionCents());
  }

  @Test
  void baseRatesByBand() {
    assertRate("0.0100", CommissionCalculator.calculate(100_000L, 60, "LOW").rate());
    assertRate("0.0150", CommissionCalculator.calculate(100_000L, 60, "MEDIUM").rate());
    assertRate("0.0200", CommissionCalculator.calculate(100_000L, 60, "HIGH").rate());
    assertEquals(1_500L, CommissionCalculator.calculate(100_000L, 60, "MEDIUM").commissionCents());
    assertEquals(2_000L, CommissionCalculator.calculate(100_000L, 60, "HIGH").commissionCents());
  }

  @Test
  void loadingAppliesOnlyAfterSixtyMonths() {
    assertRate("0.0125", CommissionCalculator.calculate(100_000L, 61, "LOW").rate());
    assertRate("0.0175", CommissionCalculator.calculate(100_000L, 61, "MEDIUM").rate());
    assertRate("0.0225", CommissionCalculator.calculate(100_000L, 61, "HIGH").rate());
    assertEquals(1_750L, CommissionCalculator.calculate(100_000L, 61, "MEDIUM").commissionCents());
  }

  @Test
  void halfUpToWholeCents() {
    // $201.00 at 1.5% = 301.5 cents -> 302 cents ($3.02), AC-04.
    var result = CommissionCalculator.calculate(20_100L, 12, "MEDIUM");
    assertEquals(302L, result.commissionCents());
  }

  @Test
  void unknownBandThrows() {
    assertThrows(
        IllegalArgumentException.class,
        () -> CommissionCalculator.calculate(100_000L, 12, "EXTREME"));
  }

  @Test
  void constantsMatchDollarThresholdsInCents() {
    assertEquals(20_000L, CommissionCalculator.NO_COMMISSION_BELOW_CENTS);
    assertEquals(2_000_000_000L, CommissionCalculator.ABOVE_MAXIMUM_CENTS);
    assertTrue(
        CommissionCalculator.ABOVE_MAXIMUM_CENTS > CommissionCalculator.NO_COMMISSION_BELOW_CENTS);
  }
}
