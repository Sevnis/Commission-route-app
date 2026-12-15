package com.example.commissionquote.vendor;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Typed vendor configuration (spec doc 02 §7). Startup fails when the base URL or API key is
 * missing/blank, and when nested settings are invalid.
 *
 * @param baseUrl vendor base URL (required)
 * @param apiKey vendor API key (required)
 * @param connectTimeout connect timeout per attempt
 * @param readTimeout response (read) timeout per attempt
 * @param retry retry settings
 * @param circuitBreaker circuit-breaker settings
 */
@Validated
@ConfigurationProperties(prefix = "vendor")
public record VendorProperties(
    @NotBlank String baseUrl,
    @NotBlank String apiKey,
    @NotNull Duration connectTimeout,
    @NotNull Duration readTimeout,
    @NotNull @Valid Retry retry,
    @NotNull @Valid CircuitBreaker circuitBreaker) {

  /**
   * Retry settings.
   *
   * @param maxAttempts maximum attempts including the first call
   * @param initialBackoff first backoff wait
   * @param multiplier exponential backoff multiplier
   * @param randomizationFactor backoff jitter factor, 0 to 1
   */
  public record Retry(
      @Min(1) int maxAttempts,
      @NotNull Duration initialBackoff,
      @NotNull BigDecimal multiplier,
      @NotNull BigDecimal randomizationFactor) {}

  /**
   * Circuit-breaker settings.
   *
   * @param windowSize sliding window size in calls
   * @param minimumCalls minimum calls in the window before failure rate is judged
   * @param failureRateThreshold failure rate percentage that opens the breaker
   * @param openDuration how long the breaker stays open
   * @param halfOpenCalls permitted trial calls in half-open state
   */
  public record CircuitBreaker(
      @Min(1) int windowSize,
      @Min(1) int minimumCalls,
      @NotNull BigDecimal failureRateThreshold,
      @NotNull Duration openDuration,
      @Min(1) int halfOpenCalls) {}
}
