package com.example.commissionquote.mock;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ApiKeyPolicyTest {
  private final ApiKeyPolicy policy = new ApiKeyPolicy("secret-key");

  @Test
  void exactMatchPasses() {
    assertTrue(policy.isValid("secret-key"));
  }

  @Test
  void mismatchesFail() {
    assertFalse(policy.isValid("secret-keY"));
    assertFalse(policy.isValid("secret-key-extra"));
    assertFalse(policy.isValid("secret"));
    assertFalse(policy.isValid(""));
  }

  @Test
  void nullFails() {
    assertFalse(policy.isValid(null));
  }

  @Test
  void nullExpectedKeyFailsFast() {
    assertThrows(NullPointerException.class, () -> new ApiKeyPolicy(null));
  }
}
