package com.example.commissionquote.api;

import com.example.commissionquote.domain.QuoteRecord;
import com.example.commissionquote.domain.RiskBand;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonInclude;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Quote response body, mapped one-to-one from the {@link QuoteRecord}. Money note: {@code
 * loanAmount} and {@code totalCommission} carry integer cents (see the README money-units note).
 * The correlation ID travels in the {@code X-Correlation-ID} header only.
 *
 * @param recordId record ID (UUID)
 * @param createdAt record creation time (UTC, ISO-8601)
 * @param outcome quote outcome
 * @param message outcome message, null for QUOTED
 * @param applicationId caller application ID echoed back, null when not supplied
 * @param loanAmount loan amount in integer cents
 * @param loanTermInMonths loan term in months
 * @param riskBand risk band
 * @param currency currency code, AUD
 * @param quoteId vendor quote ID, null unless the vendor produced a quote
 * @param commissionRate commission rate as a decimal fraction, null when no quote
 * @param totalCommission total commission in integer cents, null when no quote
 */
@JsonInclude(JsonInclude.Include.ALWAYS)
public record QuoteResponse(
    UUID recordId,
    @JsonFormat(shape = JsonFormat.Shape.STRING) Instant createdAt,
    String outcome,
    String message,
    String applicationId,
    Long loanAmount,
    Integer loanTermInMonths,
    RiskBand riskBand,
    String currency,
    String quoteId,
    BigDecimal commissionRate,
    Long totalCommission) {

  /**
   * Maps a quote record to its API response, including the per-outcome message and rate
   * normalization (trailing zeros stripped; zero rendered as {@code 0}).
   *
   * @param record the completed quote record
   * @return the API response
   */
  public static QuoteResponse from(QuoteRecord record) {
    String message =
        switch (record.outcome()) {
          case QUOTED -> null;
          case NO_COMMISSION -> "No commission payable";
          case REFERRED_TO_SUPPORT -> "Please contact customer support";
        };
    BigDecimal rate = record.commissionRate();
    if (rate != null) {
      rate = rate.signum() == 0 ? BigDecimal.ZERO : rate.stripTrailingZeros();
    }
    return new QuoteResponse(
        record.recordId(),
        record.createdAt(),
        record.outcome().name(),
        message,
        record.applicationId(),
        record.loanAmountCents(),
        record.loanTermInMonths(),
        record.riskBand(),
        record.currency(),
        record.quoteId(),
        rate,
        record.totalCommissionCents());
  }
}
