package com.example.commissionquote.mock;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Objects;

/** Constant-time comparison of the {@code api-key} header with the configured key. */
public final class ApiKeyPolicy {
  private final byte[] expected;

  /**
   * Creates the policy for an expected key.
   *
   * @param expectedApiKey expected key
   */
  public ApiKeyPolicy(String expectedApiKey) {
    this.expected =
        Objects.requireNonNull(expectedApiKey, "expectedApiKey").getBytes(StandardCharsets.UTF_8);
  }

  /**
   * Checks a provided key.
   *
   * @param providedApiKey header value, may be null
   * @return true when the provided key matches
   */
  public boolean isValid(String providedApiKey) {
    if (providedApiKey == null) {
      return false;
    }
    return MessageDigest.isEqual(expected, providedApiKey.getBytes(StandardCharsets.UTF_8));
  }
}
