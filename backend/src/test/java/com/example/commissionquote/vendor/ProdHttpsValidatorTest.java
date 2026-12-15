package com.example.commissionquote.vendor;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.Duration;
import org.junit.jupiter.api.Test;

class ProdHttpsValidatorTest {

  private static VendorProperties properties(String baseUrl) {
    return new VendorProperties(
        baseUrl,
        "key",
        Duration.ofSeconds(1),
        Duration.ofSeconds(3),
        new VendorProperties.Retry(
            3, Duration.ofMillis(200), new BigDecimal("2.0"), new BigDecimal("0.5")),
        new VendorProperties.CircuitBreaker(
            20, 20, new BigDecimal("50"), Duration.ofSeconds(30), 3));
  }

  @Test
  void httpsBaseUrlPasses() {
    assertDoesNotThrow(
        () -> new ProdHttpsValidator(properties("https://vendor.example.com")).validate());
  }

  @Test
  void httpBaseUrlFailsStartupInProd() {
    IllegalStateException thrown =
        assertThrows(
            IllegalStateException.class,
            () -> new ProdHttpsValidator(properties("http://localhost:8089")).validate());
    assertTrue(thrown.getMessage().contains("HTTPS"), thrown.getMessage());
  }

  @Test
  void missingBaseUrlFailsStartupInProd() {
    assertThrows(
        IllegalStateException.class, () -> new ProdHttpsValidator(properties(null)).validate());
  }
}
