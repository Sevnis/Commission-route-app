package com.example.commissionquote.mock;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import org.junit.jupiter.api.Test;

class MockSettingsTest {

  @Test
  void defaultsApplyWhenOnlyKeyPresent() {
    MockSettings settings = MockSettings.fromMap(Map.of("VENDOR_API_KEY", "k"));
    assertEquals("k", settings.apiKey());
    assertEquals(0.2, settings.failureRate());
    assertEquals(100L, settings.minDelayMs());
    assertEquals(800L, settings.maxDelayMs());
    assertEquals(5000L, settings.timeoutDelayMs());
  }

  @Test
  void customValuesParse() {
    MockSettings settings =
        MockSettings.fromMap(
            Map.of(
                "VENDOR_API_KEY", "k2",
                "MOCK_FAILURE_RATE", "0.5",
                "MOCK_MIN_DELAY_MS", "0",
                "MOCK_MAX_DELAY_MS", "10",
                "MOCK_TIMEOUT_DELAY_MS", "3000"));
    assertEquals(0.5, settings.failureRate());
    assertEquals(0L, settings.minDelayMs());
    assertEquals(10L, settings.maxDelayMs());
    assertEquals(3000L, settings.timeoutDelayMs());
  }

  @Test
  void blankValuesFallBackToDefaults() {
    MockSettings settings =
        MockSettings.fromMap(
            Map.of("VENDOR_API_KEY", "k", "MOCK_FAILURE_RATE", " ", "MOCK_MIN_DELAY_MS", ""));
    assertEquals(0.2, settings.failureRate());
    assertEquals(100L, settings.minDelayMs());
  }

  @Test
  void environmentSuppliesKeyAndRateInTests() {
    MockSettings settings = MockSettings.fromEnvironment();
    assertEquals("env-secret-key", settings.apiKey());
    assertEquals(0.0, settings.failureRate());
  }

  @Test
  void missingOrBlankKeyFails() {
    IllegalStateException missing =
        assertThrows(IllegalStateException.class, () -> MockSettings.fromMap(Map.of()));
    assertTrue(missing.getMessage().contains("VENDOR_API_KEY"));
    assertThrows(
        IllegalStateException.class, () -> MockSettings.fromMap(Map.of("VENDOR_API_KEY", "  ")));
  }

  @Test
  void unparseableFailureRateFails() {
    assertThrows(
        IllegalStateException.class,
        () -> MockSettings.fromMap(Map.of("VENDOR_API_KEY", "k", "MOCK_FAILURE_RATE", "abc")));
  }

  @Test
  void outOfRangeValuesPassThroughUnchanged() {
    MockSettings settings =
        MockSettings.fromMap(
            Map.of(
                "VENDOR_API_KEY",
                "k",
                "MOCK_FAILURE_RATE",
                "1.5",
                "MOCK_MIN_DELAY_MS",
                "900",
                "MOCK_MAX_DELAY_MS",
                "100",
                "MOCK_TIMEOUT_DELAY_MS",
                "-5"));
    assertEquals(1.5, settings.failureRate());
    assertEquals(900L, settings.minDelayMs());
    assertEquals(100L, settings.maxDelayMs());
    assertEquals(-5L, settings.timeoutDelayMs());
  }

  @Test
  void unparseableDelaysFail() {
    assertThrows(
        IllegalStateException.class,
        () -> MockSettings.fromMap(Map.of("VENDOR_API_KEY", "k", "MOCK_MIN_DELAY_MS", "x")));
    assertThrows(
        IllegalStateException.class,
        () ->
            MockSettings.fromMap(Map.of("VENDOR_API_KEY", "k", "MOCK_TIMEOUT_DELAY_MS", "later")));
  }
}
