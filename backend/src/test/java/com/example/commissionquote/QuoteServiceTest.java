package com.example.commissionquote;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.example.commissionquote.application.QuoteService;
import com.example.commissionquote.domain.CallContext;
import com.example.commissionquote.domain.CommissionVendorPort;
import com.example.commissionquote.domain.Outcome;
import com.example.commissionquote.domain.QuoteRecord;
import com.example.commissionquote.domain.QuoteRecorder;
import com.example.commissionquote.domain.QuoteRequest;
import com.example.commissionquote.domain.RiskBand;
import com.example.commissionquote.domain.VendorException;
import com.example.commissionquote.domain.VendorException.FailureType;
import com.example.commissionquote.domain.VendorResult;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;

class QuoteServiceTest {
  private static final UUID RECORD_ID = UUID.fromString("7f3c2a9e-5d41-4b8a-9c1e-2a6f0d9b4e11");
  private static final Instant NOW = Instant.parse("2026-12-13T04:00:00Z");
  private static final QuoteRequest REQUEST =
      new QuoteRequest(25_000_000L, 60, RiskBand.LOW, "APP-10482");

  private final List<QuoteRecord> recorded = new ArrayList<>();
  private CallContext seenContext;
  private Function<CallContext, VendorResult> behaviour;

  private QuoteRecorder recorder() {
    return recorded::add;
  }

  private CommissionVendorPort port() {
    return (request, context) -> {
      seenContext = context;
      return behaviour.apply(context);
    };
  }

  private QuoteService service(QuoteRecorder recorder) {
    return new QuoteService(port(), recorder, Clock.fixed(NOW, ZoneOffset.UTC), () -> RECORD_ID);
  }

  @BeforeEach
  void setUp() {
    MDC.put("correlationId", "corr-12345678");
    recorded.clear();
    seenContext = null;
  }

  @AfterEach
  void tearDown() {
    MDC.remove("correlationId");
  }

  @Test
  void quotedRecordsEverythingAndPassesContext() {
    behaviour = context -> new VendorResult.Quoted("Q-1", new BigDecimal("0.01"), 250_000L);
    QuoteRecord record = service(recorder()).quote(REQUEST);

    assertEquals(RECORD_ID, record.recordId());
    assertEquals(NOW, record.createdAt());
    assertEquals("corr-12345678", record.correlationId());
    assertNull(record.requestedBy());
    assertEquals("APP-10482", record.applicationId());
    assertEquals(25_000_000L, record.loanAmountCents());
    assertEquals(60, record.loanTermInMonths());
    assertEquals(RiskBand.LOW, record.riskBand());
    assertEquals("AUD", record.currency());
    assertEquals(Outcome.QUOTED, record.outcome());
    assertEquals("Q-1", record.quoteId());
    assertEquals(0, record.commissionRate().compareTo(new BigDecimal("0.01")));
    assertEquals(250_000L, record.totalCommissionCents());
    assertEquals(1, recorded.size());
    assertSame(record, recorded.get(0));
    assertEquals(RECORD_ID, seenContext.recordId());
    assertEquals("corr-12345678", seenContext.correlationId());
  }

  @Test
  void noCommissionWhenRateAndTotalBothZero() {
    behaviour = context -> new VendorResult.Quoted("Q-2", BigDecimal.ZERO, 0L);
    QuoteRecord record = service(recorder()).quote(REQUEST);

    assertEquals(Outcome.NO_COMMISSION, record.outcome());
    assertEquals("Q-2", record.quoteId());
    assertEquals(0, record.commissionRate().signum());
    assertEquals(0L, record.totalCommissionCents());
    assertEquals(1, recorded.size());
  }

  @Test
  void aboveMaximumIsReferredWithNullQuoteFields() {
    behaviour = context -> new VendorResult.AboveMaximum();
    QuoteRecord record = service(recorder()).quote(REQUEST);

    assertEquals(Outcome.REFERRED_TO_SUPPORT, record.outcome());
    assertNull(record.quoteId());
    assertNull(record.commissionRate());
    assertNull(record.totalCommissionCents());
    assertEquals("APP-10482", record.applicationId());
    assertEquals(1, recorded.size());
  }

  @Test
  void largeAmountStillCallsVendor() {
    behaviour = context -> new VendorResult.Quoted("Q-3", new BigDecimal("0.02"), 12_000_000L);
    QuoteRecord record =
        service(recorder()).quote(new QuoteRequest(600_000_000L, 12, RiskBand.HIGH, null));

    assertEquals(Outcome.QUOTED, record.outcome());
    assertEquals(600_000_000L, record.loanAmountCents());
    assertNull(record.applicationId());
  }

  @Test
  void inconsistentZeroRateIsInvalidVendorResponse() {
    behaviour = context -> new VendorResult.Quoted("Q-4", BigDecimal.ZERO, 5L);
    VendorException thrown =
        assertThrows(VendorException.class, () -> service(recorder()).quote(REQUEST));
    assertEquals(FailureType.INVALID_RESPONSE, thrown.type());
    assertTrue(recorded.isEmpty());
  }

  @Test
  void inconsistentZeroTotalIsInvalidVendorResponse() {
    behaviour = context -> new VendorResult.Quoted("Q-5", new BigDecimal("0.01"), 0L);
    VendorException thrown =
        assertThrows(VendorException.class, () -> service(recorder()).quote(REQUEST));
    assertEquals(FailureType.INVALID_RESPONSE, thrown.type());
    assertTrue(recorded.isEmpty());
  }

  @Test
  void vendorFailurePropagatesAndNothingIsRecorded() {
    behaviour =
        context -> {
          throw new VendorException(FailureType.AUTH, 401, "bad key");
        };
    VendorException thrown =
        assertThrows(VendorException.class, () -> service(recorder()).quote(REQUEST));
    assertEquals(FailureType.AUTH, thrown.type());
    assertTrue(recorded.isEmpty());
  }

  @Test
  void recorderFailurePropagates() {
    behaviour = context -> new VendorResult.Quoted("Q-6", new BigDecimal("0.01"), 100L);
    QuoteRecorder failing =
        record -> {
          throw new IllegalStateException("recording unavailable");
        };
    IllegalStateException thrown =
        assertThrows(IllegalStateException.class, () -> service(failing).quote(REQUEST));
    assertEquals("recording unavailable", thrown.getMessage());
  }
}
