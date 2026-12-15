package com.example.commissionquote.mock;

import java.util.Objects;
import java.util.function.DoubleSupplier;

/**
 * Decides random failure modes and normal-response delays (spec doc 04 §4). A failing request picks
 * one of three modes with equal chance: 500, 503, or too-slow (504-class delay). The random source
 * is injected so tests are deterministic.
 */
public final class ChaosPolicy {

  /** What should happen to a valid request. */
  public enum Decision {
    /** Answer normally. */
    NONE,
    /** Fail with a 500 after a normal delay. */
    SERVER_ERROR,
    /** Fail with a 503 after a normal delay. */
    UNAVAILABLE,
    /** Answer too slowly (504 after the timeout delay). */
    TOO_SLOW
  }

  private final MockSettings settings;
  private final DoubleSupplier random;

  /**
   * Creates the policy.
   *
   * @param settings mock settings (failure rate and delays)
   * @param random source of doubles in [0, 1)
   */
  public ChaosPolicy(MockSettings settings, DoubleSupplier random) {
    this.settings = Objects.requireNonNull(settings, "settings");
    this.random = Objects.requireNonNull(random, "random");
  }

  /**
   * Decides the fate of one valid request.
   *
   * @return the decision
   */
  public Decision decide() {
    if (random.getAsDouble() >= settings.failureRate()) {
      return Decision.NONE;
    }
    double mode = random.getAsDouble();
    if (mode < 1.0 / 3.0) {
      return Decision.SERVER_ERROR;
    }
    if (mode < 2.0 / 3.0) {
      return Decision.UNAVAILABLE;
    }
    return Decision.TOO_SLOW;
  }

  /**
   * Returns a normal-response delay drawn uniformly from the configured range (inclusive).
   *
   * @return delay in milliseconds
   */
  public long normalDelayMs() {
    long min = settings.minDelayMs();
    long max = settings.maxDelayMs();
    if (max <= min) {
      return min;
    }
    long span = max - min + 1;
    long delay = min + (long) (random.getAsDouble() * span);
    return Math.min(delay, max);
  }

  /**
   * Returns the too-slow failure delay.
   *
   * @return delay in milliseconds
   */
  public long timeoutDelayMs() {
    return settings.timeoutDelayMs();
  }
}
