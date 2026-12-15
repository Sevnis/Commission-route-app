package com.example.commissionquote.mock;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.github.tomakehurst.wiremock.client.ResponseDefinitionBuilder;
import com.github.tomakehurst.wiremock.extension.ResponseDefinitionTransformerV2;
import com.github.tomakehurst.wiremock.http.Request;
import com.github.tomakehurst.wiremock.http.ResponseDefinition;
import com.github.tomakehurst.wiremock.stubbing.ServeEvent;
import java.security.SecureRandom;
import java.util.UUID;
import java.util.function.DoubleSupplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * WireMock glue for the vendor commission API (spec doc 04 §2). Processing order: 1) api-key check,
 * 2) body validation, 3) chaos, 4) above-maximum limit, 5) calculate. Steps 1–2 are never random.
 * Money fields carry integer cents.
 */
public class CommissionQuoteTransformer implements ResponseDefinitionTransformerV2 {
  private static final Logger LOG = LoggerFactory.getLogger(CommissionQuoteTransformer.class);
  private static final String VENDOR_PROBLEMS = "https://vendor.example.com/problems/";

  private final ApiKeyPolicy apiKeyPolicy;
  private final QuoteRequestParser parser = new QuoteRequestParser();
  private final ChaosPolicy chaos;
  private final ObjectMapper mapper = new ObjectMapper();

  /** Creates the transformer from environment settings (service-loader construction). */
  public CommissionQuoteTransformer() {
    this(MockSettings.fromEnvironment(), new SecureRandom()::nextDouble);
  }

  CommissionQuoteTransformer(MockSettings settings, DoubleSupplier random) {
    this.apiKeyPolicy = new ApiKeyPolicy(settings.apiKey());
    this.chaos = new ChaosPolicy(settings, random);
  }

  @Override
  public String getName() {
    return "commission-quote";
  }

  @Override
  public boolean applyGlobally() {
    return false;
  }

  @Override
  public ResponseDefinition transform(ServeEvent serveEvent) {
    Request request = serveEvent.getRequest();
    String correlationId = request.getHeader("X-Correlation-ID");
    LOG.info("request correlationId={}", correlationId);

    if (!apiKeyPolicy.isValid(request.getHeader("api-key"))) {
      return problem(
          401,
          "Invalid API key",
          "A valid api-key header is required.",
          "INVALID_API_KEY",
          correlationId,
          0L);
    }

    QuoteRequestParser.Parsed parsed;
    try {
      parsed = parser.parse(request.getBodyAsString());
    } catch (QuoteRequestParser.InvalidRequestException e) {
      return problem(
          400,
          "Invalid request",
          "The request body is invalid.",
          "INVALID_REQUEST",
          correlationId,
          0L);
    }

    ChaosPolicy.Decision decision = chaos.decide();
    switch (decision) {
      case SERVER_ERROR:
        return simulatedFailure(500, chaos.normalDelayMs(), correlationId);
      case UNAVAILABLE:
        return simulatedFailure(503, chaos.normalDelayMs(), correlationId);
      case TOO_SLOW:
        return simulatedFailure(504, chaos.timeoutDelayMs(), correlationId);
      default:
        break;
    }

    if (parsed.loanAmountCents() > CommissionCalculator.ABOVE_MAXIMUM_CENTS) {
      return problem(
          422,
          "Amount above maximum",
          "Please contact customer support.",
          "AMOUNT_ABOVE_MAXIMUM",
          correlationId,
          chaos.normalDelayMs());
    }

    CommissionCalculator.Result result =
        CommissionCalculator.calculate(
            parsed.loanAmountCents(), parsed.loanTermInMonths(), parsed.riskBand());
    ObjectNode body = mapper.createObjectNode();
    body.put("quoteId", "Q-" + UUID.randomUUID());
    body.put("commissionRate", result.rate());
    body.put("totalCommission", result.commissionCents());
    return response(200, body.toString(), "application/json", chaos.normalDelayMs(), correlationId);
  }

  private ResponseDefinition simulatedFailure(int status, long delayMs, String correlationId) {
    return problem(
        status,
        "Simulated failure",
        "Simulated vendor failure.",
        "SIMULATED_FAILURE",
        correlationId,
        delayMs);
  }

  private ResponseDefinition problem(
      int status, String title, String detail, String code, String correlationId, long delayMs) {
    ObjectNode body = mapper.createObjectNode();
    body.put("type", VENDOR_PROBLEMS + kebab(code));
    body.put("title", title);
    body.put("status", status);
    body.put("detail", detail);
    body.put("code", code);
    return response(status, body.toString(), "application/problem+json", delayMs, correlationId);
  }

  private ResponseDefinition response(
      int status, String body, String contentType, long delayMs, String correlationId) {
    ResponseDefinitionBuilder builder =
        ResponseDefinitionBuilder.responseDefinition()
            .withStatus(status)
            .withBody(body)
            .withHeader("Content-Type", contentType);
    if (correlationId != null) {
      builder.withHeader("X-Correlation-ID", correlationId);
    }
    if (delayMs > 0) {
      builder.withFixedDelay((int) delayMs);
    }
    return builder.build();
  }

  private static String kebab(String code) {
    return code.toLowerCase(java.util.Locale.ROOT).replace('_', '-');
  }
}
