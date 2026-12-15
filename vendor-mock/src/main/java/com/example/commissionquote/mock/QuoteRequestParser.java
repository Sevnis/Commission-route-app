package com.example.commissionquote.mock;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Set;

/**
 * Reads and checks the vendor request body. The wire field {@code loanAmount} carries integer cents
 * (the agreed cents design). Amount must be a non-negative integer, term a positive whole number,
 * risk band one of LOW/MEDIUM/HIGH. The backend's 12–480 month rule is deliberately not applied
 * here; it belongs to the backend (spec doc 04 §3).
 */
public final class QuoteRequestParser {
  private static final Set<String> RISK_BANDS = Set.of("LOW", "MEDIUM", "HIGH");

  private final ObjectMapper mapper = new ObjectMapper();

  /** Raised when the body is missing, unparseable, or has invalid fields. */
  public static class InvalidRequestException extends RuntimeException {
    private static final long serialVersionUID = 1L;

    /**
     * Creates the exception.
     *
     * @param message safe detail message
     */
    public InvalidRequestException(String message) {
      super(message);
    }
  }

  /**
   * A parsed quote request.
   *
   * @param loanAmountCents loan amount in integer cents
   * @param loanTermInMonths loan term in months (positive)
   * @param riskBand risk band
   */
  public record Parsed(long loanAmountCents, int loanTermInMonths, String riskBand) {}

  /**
   * Parses and validates a request body.
   *
   * @param body raw request body, may be null
   * @return the parsed request
   * @throws InvalidRequestException when the body is invalid
   */
  public Parsed parse(String body) {
    if (body == null) {
      throw new InvalidRequestException("Request body is required");
    }
    JsonNode node;
    try {
      node = mapper.readTree(body);
    } catch (Exception e) {
      throw new InvalidRequestException("Request body must be valid JSON");
    }
    if (!node.isObject()) {
      throw new InvalidRequestException("Request body must be a JSON object");
    }
    JsonNode amount = node.get("loanAmount");
    if (amount == null
        || !amount.isIntegralNumber()
        || !amount.canConvertToLong()
        || amount.longValue() < 0) {
      throw new InvalidRequestException("loanAmount must be a non-negative integer");
    }
    JsonNode term = node.get("loanTermInMonths");
    if (term == null
        || !term.isIntegralNumber()
        || !term.canConvertToInt()
        || term.longValue() < 1) {
      throw new InvalidRequestException("loanTermInMonths must be a positive whole number");
    }
    JsonNode risk = node.get("riskBand");
    if (risk == null || !risk.isTextual() || !RISK_BANDS.contains(risk.textValue())) {
      throw new InvalidRequestException("riskBand must be LOW, MEDIUM or HIGH");
    }
    return new Parsed(amount.longValue(), (int) term.longValue(), risk.textValue());
  }
}
