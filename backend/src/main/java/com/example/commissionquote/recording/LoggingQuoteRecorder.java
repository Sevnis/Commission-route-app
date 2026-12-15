package com.example.commissionquote.recording;

import com.example.commissionquote.domain.QuoteRecord;
import com.example.commissionquote.domain.QuoteRecorder;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/** MVP {@link QuoteRecorder}: logs every quote record (structured ECS logging lands later). */
@Service
@Slf4j
public class LoggingQuoteRecorder implements QuoteRecorder {

  @Override
  public void record(QuoteRecord record) {
    log.info(
        "quote.recorded recordId={} createdAt={} correlationId={} requestedBy={} "
            + "applicationId={} loanAmountCents={} loanTermInMonths={} riskBand={} currency={} "
            + "outcome={} quoteId={} commissionRate={} totalCommissionCents={}",
        record.recordId(),
        record.createdAt(),
        record.correlationId(),
        record.requestedBy(),
        record.applicationId(),
        record.loanAmountCents(),
        record.loanTermInMonths(),
        record.riskBand(),
        record.currency(),
        record.outcome(),
        record.quoteId(),
        record.commissionRate(),
        record.totalCommissionCents());
  }
}
