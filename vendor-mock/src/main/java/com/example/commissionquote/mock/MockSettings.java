package com.example.commissionquote.mock;

import java.util.Map;

/**
 * Mock configuration read from environment variables (spec doc 04 §4). A missing API key or an
 * unparseable number stops startup; out-of-range numeric values pass through unchanged. The
 * transformer is constructed by WireMock's service loader, so an {@link IllegalStateException}
 * here prevents the mock from starting with a bad configuration.
 *
 * @param apiKey expected {@code api-key} header value (required)
 * @param failureRate share of valid requests that fail, 0 to 1
 * @param minDelayMs lowest normal-response delay in milliseconds
 * @param maxDelayMs highest normal-response delay in milliseconds
 * @param timeoutDelayMs delay for the too-slow failure mode in milliseconds
 */
public record MockSettings(
    String apiKey, double failureRate, long minDelayMs, long maxDelayMs, long timeoutDelayMs) {

  /** Reads settings from the process environment. */
  public static MockSettings fromEnvironment() {
    return fromMap(System.getenv());
  }

  /**
   * Builds settings from a named-values map, applying defaults for absent or blank values.
   *
   * @param env values by environment-variable name
   * @return validated settings
   */
  public static MockSettings fromMap(Map<String, String> env) {
    String key = env.get("VENDOR_API_KEY");
    if (key == null || key.isBlank()) {
      throw new IllegalStateException("VENDOR_API_KEY is required");
    }
    double failureRate = parseDouble(env.get("MOCK_FAILURE_RATE"), 0.2, "MOCK_FAILURE_RATE");
    long minDelay = parseLong(env.get("MOCK_MIN_DELAY_MS"), 100L, "MOCK_MIN_DELAY_MS");
    long maxDelay = parseLong(env.get("MOCK_MAX_DELAY_MS"), 800L, "MOCK_MAX_DELAY_MS");
    long timeoutDelay = parseLong(env.get("MOCK_TIMEOUT_DELAY_MS"), 5000L, "MOCK_TIMEOUT_DELAY_MS");
    return new MockSettings(key, failureRate, minDelay, maxDelay, timeoutDelay);
  }

  private static double parseDouble(String value, double defaultValue, String name) {
    if (value == null || value.isBlank()) {
      return defaultValue;
    }
    try {
      return Double.parseDouble(value.trim());
    } catch (NumberFormatException e) {
      throw new IllegalStateException(name + " is not a number", e);
    }
  }

  private static long parseLong(String value, long defaultValue, String name) {
    if (value == null || value.isBlank()) {
      return defaultValue;
    }
    try {
      return Long.parseLong(value.trim());
    } catch (NumberFormatException e) {
      throw new IllegalStateException(name + " is not a number", e);
    }
  }
}
