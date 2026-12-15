package com.example.commissionquote.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.example.commissionquote.domain.Outcome;
import com.example.commissionquote.domain.QuoteRecord;
import com.example.commissionquote.domain.RiskBand;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class QuoteResponseTest {
  private static final UUID RECORD_ID = UUID.fromString("7f3c2a9e-5d41-4b8a-9c1e-2a6f0d9b4e11");
  private static final Instant NOW = Instant.parse("2026-12-13T04:00:00Z");

  private static QuoteRecord record(Outcome outcome, BigDecimal rate, Long total) {
    return new QuoteRecord(
        RECORD_ID,
        NOW,
        "corr-12345678",
        null,
        "APP-1",
        25_000_000L,
        72,
        RiskBand.LOW,
        "AUD",
        outcome,
        outcome == Outcome.REFERRED_TO_SUPPORT ? null : "Q-1",
        rate,
        total);
  }

  @Test
  void quotedHasNullMessageAndStrippedRate() {
    QuoteResponse response =
        QuoteResponse.from(record(Outcome.QUOTED, new BigDecimal("0.0125"), 312_500L));
    assertEquals(RECORD_ID, response.recordId());
    assertEquals(NOW, response.createdAt());
    assertEquals("QUOTED", response.outcome());
    assertNull(response.message());
    assertEquals("APP-1", response.applicationId());
    assertEquals(25_000_000L, response.loanAmount());
    assertEquals(72, response.loanTermInMonths());
    assertEquals(RiskBand.LOW, response.riskBand());
    assertEquals("AUD", response.currency());
    assertEquals("Q-1", response.quoteId());
    assertEquals("0.0125", response.commissionRate().toPlainString());
    assertEquals(312_500L, response.totalCommission());
  }

  @Test
  void trailingZerosAreStrippedFromRate() {
    QuoteResponse response =
        QuoteResponse.from(record(Outcome.QUOTED, new BigDecimal("0.0150"), 100L));
    assertEquals("0.015", response.commissionRate().toPlainString());
  }

  @Test
  void noCommissionMessageAndZeroRate() {
    QuoteResponse response = QuoteResponse.from(record(Outcome.NO_COMMISSION, BigDecimal.ZERO, 0L));
    assertEquals("No commission payable", response.message());
    assertEquals("0", response.commissionRate().toPlainString());
    assertEquals(0L, response.totalCommission());
    assertEquals("Q-1", response.quoteId());
  }

  @Test
  void referredMessageWithNullQuoteFields() {
    QuoteResponse response = QuoteResponse.from(record(Outcome.REFERRED_TO_SUPPORT, null, null));
    assertEquals("Please contact customer support", response.message());
    assertNull(response.quoteId());
    assertNull(response.commissionRate());
    assertNull(response.totalCommission());
    assertEquals(25_000_000L, response.loanAmount());
  }
}
