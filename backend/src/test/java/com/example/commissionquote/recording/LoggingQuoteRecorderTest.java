package com.example.commissionquote.recording;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.example.commissionquote.domain.Outcome;
import com.example.commissionquote.domain.QuoteRecord;
import com.example.commissionquote.domain.RiskBand;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;

class LoggingQuoteRecorderTest {

  @Test
  void logsQuoteRecordedEventWithEveryField() {
    Logger logger = (Logger) LoggerFactory.getLogger(LoggingQuoteRecorder.class);
    ListAppender<ILoggingEvent> appender = new ListAppender<>();
    appender.start();
    logger.addAppender(appender);
    try {
      QuoteRecord record =
          new QuoteRecord(
              UUID.fromString("7f3c2a9e-5d41-4b8a-9c1e-2a6f0d9b4e11"),
              Instant.parse("2026-12-13T04:00:00Z"),
              "corr-12345678",
              null,
              "APP-10482",
              25_000_000L,
              72,
              RiskBand.LOW,
              "AUD",
              Outcome.QUOTED,
              "Q-1",
              new BigDecimal("0.0125"),
              312_500L);
      new LoggingQuoteRecorder().record(record);
    } finally {
      logger.detachAppender(appender);
      appender.stop();
    }
    assertEquals(1, appender.list.size());
    String message = appender.list.get(0).getFormattedMessage();
    assertTrue(message.startsWith("quote.recorded"), message);
    assertTrue(message.contains("correlationId=corr-12345678"), message);
    assertTrue(message.contains("applicationId=APP-10482"), message);
    assertTrue(message.contains("loanAmountCents=25000000"), message);
    assertTrue(message.contains("outcome=QUOTED"), message);
    assertTrue(message.contains("quoteId=Q-1"), message);
    assertTrue(message.contains("totalCommissionCents=312500"), message);
  }
}
