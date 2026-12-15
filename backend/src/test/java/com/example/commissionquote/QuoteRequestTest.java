package com.example.commissionquote;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.example.commissionquote.api.QuoteRequest;
import com.example.commissionquote.domain.RiskBand;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import java.util.Set;
import org.junit.jupiter.api.Test;

class QuoteRequestTest {
  private static final Validator VALIDATOR =
      Validation.buildDefaultValidatorFactory().getValidator();

  private static Set<String> fields(QuoteRequest request) {
    return VALIDATOR.validate(request).stream()
        .map(v -> v.getPropertyPath().toString())
        .collect(java.util.stream.Collectors.toSet());
  }

  private static QuoteRequest request(Long amount, Integer term, RiskBand risk, String appId) {
    return new QuoteRequest(amount, term, risk, appId);
  }

  @Test
  void validRequests() {
    assertTrue(VALIDATOR.validate(request(0L, 12, RiskBand.LOW, null)).isEmpty());
    assertTrue(VALIDATOR.validate(request(10000L, 480, RiskBand.HIGH, "APP-1.2_x")).isEmpty());
    assertTrue(
        VALIDATOR
            .validate(request(99_999_999_999_999L, 60, RiskBand.MEDIUM, "a".repeat(50)))
            .isEmpty());
  }

  @Test
  void amountViolations() {
    assertEquals(Set.of("loanAmount"), fields(request(null, 60, RiskBand.LOW, null)));
    assertEquals(Set.of("loanAmount"), fields(request(-1L, 60, RiskBand.LOW, null)));
    assertEquals(
        Set.of("loanAmount"), fields(request(100_000_000_000_000L, 60, RiskBand.LOW, null)));
  }

  @Test
  void termViolationsUseRangeMessage() {
    Set<ConstraintViolation<QuoteRequest>> violations =
        VALIDATOR.validate(request(10000L, 11, RiskBand.LOW, null));
    assertEquals(Set.of("loanTermInMonths"), fields(request(10000L, 11, RiskBand.LOW, null)));
    assertTrue(
        violations.stream().anyMatch(v -> v.getMessage().equals("must be between 12 and 480")));
    assertEquals(Set.of("loanTermInMonths"), fields(request(10000L, 481, RiskBand.LOW, null)));
    assertEquals(Set.of("loanTermInMonths"), fields(request(10000L, null, RiskBand.LOW, null)));
  }

  @Test
  void riskBandRequired() {
    assertEquals(Set.of("riskBand"), fields(request(10000L, 60, null, null)));
  }

  @Test
  void applicationIdViolations() {
    assertEquals(Set.of("applicationId"), fields(request(10000L, 60, RiskBand.LOW, "")));
    assertEquals(Set.of("applicationId"), fields(request(10000L, 60, RiskBand.LOW, " APP-1")));
    assertEquals(Set.of("applicationId"), fields(request(10000L, 60, RiskBand.LOW, "APP 1")));
    assertEquals(
        Set.of("applicationId"), fields(request(10000L, 60, RiskBand.LOW, "a".repeat(51))));
    assertEquals(Set.of("applicationId"), fields(request(10000L, 60, RiskBand.LOW, "APP/1")));
  }
}
