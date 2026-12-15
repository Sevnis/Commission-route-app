package com.example.commissionquote.mock;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.function.DoubleSupplier;
import org.junit.jupiter.api.Test;

class ChaosPolicyTest {

  private static DoubleSupplier queue(double... values) {
    Deque<Double> deque = new ArrayDeque<>();
    for (double value : values) {
      deque.addLast(value);
    }
    return deque::removeFirst;
  }

  private static ChaosPolicy policy(
      double rate, long min, long max, long timeout, DoubleSupplier random) {
    return new ChaosPolicy(new MockSettings("k", rate, min, max, timeout), random);
  }

  @Test
  void passesWhenRollAtOrAboveFailureRate() {
    assertEquals(ChaosPolicy.Decision.NONE, policy(0.2, 0, 0, 5000, queue(0.99)).decide());
    assertEquals(ChaosPolicy.Decision.NONE, policy(0.0, 0, 0, 5000, queue(0.0)).decide());
    assertEquals(ChaosPolicy.Decision.NONE, policy(0.2, 0, 0, 5000, queue(0.2)).decide());
  }

  @Test
  void failureModesSplitIntoThirds() {
    assertEquals(
        ChaosPolicy.Decision.SERVER_ERROR, policy(1.0, 0, 0, 5000, queue(0.0, 0.0)).decide());
    assertEquals(
        ChaosPolicy.Decision.UNAVAILABLE, policy(1.0, 0, 0, 5000, queue(0.0, 0.5)).decide());
    assertEquals(ChaosPolicy.Decision.TOO_SLOW, policy(1.0, 0, 0, 5000, queue(0.0, 0.99)).decide());
  }

  @Test
  void modeBoundariesFallIntoNextThird() {
    assertEquals(
        ChaosPolicy.Decision.UNAVAILABLE, policy(1.0, 0, 0, 5000, queue(0.0, 1.0 / 3.0)).decide());
    assertEquals(
        ChaosPolicy.Decision.TOO_SLOW, policy(1.0, 0, 0, 5000, queue(0.0, 2.0 / 3.0)).decide());
  }

  @Test
  void fixedDelayDoesNotConsumeRandom() {
    ChaosPolicy policy =
        policy(
            0.2,
            42,
            42,
            5000,
            () -> {
              throw new AssertionError("random must not be consumed");
            });
    assertEquals(42L, policy.normalDelayMs());
  }

  @Test
  void delayDrawsUniformlyWithinRange() {
    assertEquals(10L, policy(0.2, 10, 20, 5000, queue(0.0)).normalDelayMs());
    assertEquals(15L, policy(0.2, 10, 20, 5000, queue(0.5)).normalDelayMs());
    assertEquals(20L, policy(0.2, 10, 20, 5000, queue(0.999)).normalDelayMs());
  }

  @Test
  void delayClampsAtMaximum() {
    assertEquals(20L, policy(0.2, 10, 20, 5000, queue(1.0)).normalDelayMs());
  }

  @Test
  void timeoutDelayPassesThrough() {
    assertEquals(1234L, policy(0.2, 10, 20, 1234, queue()).timeoutDelayMs());
  }

  @Test
  void nullArgumentsFailFast() {
    assertThrows(NullPointerException.class, () -> new ChaosPolicy(null, () -> 0.0));
    assertThrows(
        NullPointerException.class,
        () -> new ChaosPolicy(new MockSettings("k", 0.2, 0, 0, 0), null));
  }
}
