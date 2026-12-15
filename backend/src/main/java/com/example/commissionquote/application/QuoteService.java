package com.example.commissionquote.application;

import com.example.commissionquote.domain.CallContext;
import com.example.commissionquote.domain.CommissionVendorPort;
import com.example.commissionquote.domain.Outcome;
import com.example.commissionquote.domain.QuoteRecord;
import com.example.commissionquote.domain.QuoteRecorder;
import com.example.commissionquote.domain.QuoteRequest;
import com.example.commissionquote.domain.VendorException;
import com.example.commissionquote.domain.VendorResult;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import java.util.function.Supplier;
import lombok.RequiredArgsConstructor;
import org.slf4j.MDC;
import org.springframework.stereotype.Service;

/**
 * Decides the outcome of a quote request, records it, and returns the record. Depends only on
 * domain types plus the {@code @Service} stereotype. The backend applies no money limits of its
 * own; those belong to the vendor (API-07).
 */
@Service
@RequiredArgsConstructor
public class QuoteService {
  private final CommissionVendorPort vendor;
  private final QuoteRecorder recorder;
  private final Clock clock;
  private final Supplier<UUID> idSupplier;

  /**
   * Produces and records the outcome for one quote request. The record is written before the
   * response is returned; a recording failure propagates and fails the request (API-13).
   *
   * @param request the validated quote request
   * @return the recorded quote
   * @throws VendorException when the vendor call fails
   */
  public QuoteRecord quote(QuoteRequest request) {
    UUID recordId = idSupplier.get();
    Instant createdAt = Instant.now(clock);
    String correlationId = MDC.get("correlationId");
    CallContext context = new CallContext(correlationId, recordId);
    VendorResult result = vendor.requestQuote(request, context);

    Outcome outcome;
    String quoteId = null;
    BigDecimal rate = null;
    Long totalCents = null;
    if (result instanceof VendorResult.AboveMaximum) {
      outcome = Outcome.REFERRED_TO_SUPPORT;
    } else {
      VendorResult.Quoted quoted = (VendorResult.Quoted) result;
      boolean rateZero = quoted.commissionRate().signum() == 0;
      boolean totalZero = quoted.totalCommissionCents() == 0L;
      if (rateZero && totalZero) {
        outcome = Outcome.NO_COMMISSION;
      } else if (!rateZero && !totalZero) {
        outcome = Outcome.QUOTED;
      } else {
        throw new VendorException(
            VendorException.FailureType.INVALID_RESPONSE,
            null,
            "Vendor response has inconsistent zero values");
      }
      quoteId = quoted.quoteId();
      rate = quoted.commissionRate();
      totalCents = quoted.totalCommissionCents();
    }

    QuoteRecord record =
        new QuoteRecord(
            recordId,
            createdAt,
            correlationId,
            null,
            request.applicationId(),
            request.loanAmountCents(),
            request.loanTermInMonths(),
            request.riskBand(),
            "AUD",
            outcome,
            quoteId,
            rate,
            totalCents);
    recorder.record(record);
    return record;
  }
}
