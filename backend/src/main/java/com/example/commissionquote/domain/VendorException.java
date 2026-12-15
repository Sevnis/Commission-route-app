package com.example.commissionquote.domain;

/**
 * Every vendor failure, including an open circuit breaker. This is the only failure type other
 * packages see; HTTP and resilience-library exceptions never escape the {@code vendor} package.
 */
public class VendorException extends RuntimeException {
  private static final long serialVersionUID = 1L;

  /** Classification of a vendor failure, used for retry/breaker decisions and API mapping. */
  public enum FailureType {
    TIMEOUT,
    UNREACHABLE,
    SERVER_ERROR,
    INVALID_RESPONSE,
    AUTH,
    REJECTED,
    CIRCUIT_OPEN
  }

  private final FailureType type;
  private final Integer status;

  /**
   * Creates a vendor failure.
   *
   * @param type failure classification
   * @param status vendor HTTP status, or null when no response was received
   * @param message safe detail message (never contains secrets or raw vendor text)
   */
  public VendorException(FailureType type, Integer status, String message) {
    super(message);
    this.type = type;
    this.status = status;
  }

  /**
   * Creates a vendor failure with a cause.
   *
   * @param type failure classification
   * @param status vendor HTTP status, or null when no response was received
   * @param message safe detail message (never contains secrets or raw vendor text)
   * @param cause underlying failure
   */
  public VendorException(FailureType type, Integer status, String message, Throwable cause) {
    super(message, cause);
    this.type = type;
    this.status = status;
  }

  /**
   * Returns the failure classification.
   *
   * @return the failure type
   */
  public FailureType type() {
    return type;
  }

  /**
   * Returns the vendor HTTP status when a response was received.
   *
   * @return the vendor status, or null
   */
  public Integer status() {
    return status;
  }
}
