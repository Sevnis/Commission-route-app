package com.example.commissionquote.mock;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.core.WireMockConfiguration;
import com.github.tomakehurst.wiremock.extension.Extension;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.ServiceLoader;
import java.util.function.DoubleSupplier;
import org.junit.jupiter.api.Test;

class CommissionQuoteTransformerTest {
  private static final String VALID =
      "{\"loanAmount\":25000000,\"loanTermInMonths\":72,\"riskBand\":\"LOW\"}";
  private final ObjectMapper mapper = new ObjectMapper();
  private final HttpClient http = HttpClient.newHttpClient();

  private record Result(HttpResponse<String> response, long elapsedMs) {}

  private static DoubleSupplier queue(double... values) {
    Deque<Double> deque = new ArrayDeque<>();
    for (double value : values) {
      deque.addLast(value);
    }
    return deque::removeFirst;
  }

  private static CommissionQuoteTransformer transformer(double failureRate, DoubleSupplier random) {
    return new CommissionQuoteTransformer(
        new MockSettings("secret", failureRate, 0, 0, 250), random);
  }

  private Result call(
      CommissionQuoteTransformer transformer, String apiKey, String correlationId, String body)
      throws Exception {
    WireMockServer server =
        new WireMockServer(new WireMockConfiguration().dynamicPort().extensions(transformer));
    server.start();
    try {
      server.stubFor(
          post("/api/v1/commission-quotes")
              .willReturn(aResponse().withStatus(200).withTransformers("commission-quote")));
      HttpRequest.Builder builder =
          HttpRequest.newBuilder(URI.create(server.baseUrl() + "/api/v1/commission-quotes"))
              .timeout(Duration.ofSeconds(10))
              .header("Content-Type", "application/json")
              .POST(HttpRequest.BodyPublishers.ofString(body));
      if (apiKey != null) {
        builder.header("api-key", apiKey);
      }
      if (correlationId != null) {
        builder.header("X-Correlation-ID", correlationId);
      }
      long started = System.nanoTime();
      HttpResponse<String> response =
          http.send(builder.build(), HttpResponse.BodyHandlers.ofString());
      long elapsedMs = (System.nanoTime() - started) / 1_000_000L;
      return new Result(response, elapsedMs);
    } finally {
      server.stop();
    }
  }

  @Test
  void transformerIdentity() {
    CommissionQuoteTransformer transformer = transformer(0.0, queue());
    assertEquals("commission-quote", transformer.getName());
    assertFalse(transformer.applyGlobally());
  }

  @Test
  void quotedSuccessEchoesCorrelationAndFormatsQuoteId() throws Exception {
    Result result = call(transformer(0.0, queue(0.99)), "secret", "corr-12345678", VALID);
    HttpResponse<String> response = result.response();
    assertEquals(200, response.statusCode());
    assertTrue(
        response.headers().firstValue("Content-Type").orElse("").startsWith("application/json"));
    assertEquals("corr-12345678", response.headers().firstValue("X-Correlation-ID").orElse(null));
    JsonNode body = mapper.readTree(response.body());
    assertTrue(body.get("quoteId").asText().startsWith("Q-"), body.toString());
    assertEquals(0.0125, body.get("commissionRate").asDouble(), 1e-9);
    assertEquals(312500L, body.get("totalCommission").asLong());
  }

  @Test
  void successWithoutCorrelationHasNoCorrelationHeader() throws Exception {
    Result result =
        call(
            transformer(0.0, queue(0.99)),
            "secret",
            null,
            "{\"loanAmount\":100,\"loanTermInMonths\":12,\"riskBand\":\"LOW\"}");
    assertEquals(200, result.response().statusCode());
    assertTrue(result.response().headers().firstValue("X-Correlation-ID").isEmpty());
    JsonNode body = mapper.readTree(result.response().body());
    assertEquals(0L, body.get("totalCommission").asLong());
    assertEquals(0.0, body.get("commissionRate").asDouble(), 1e-9);
  }

  @Test
  void wrongKeyWinsOverGarbageBody() throws Exception {
    Result result = call(transformer(0.0, queue()), "wrong", null, "garbage");
    assertEquals(401, result.response().statusCode());
    JsonNode body = mapper.readTree(result.response().body());
    assertEquals("INVALID_API_KEY", body.get("code").asText());
    assertEquals("https://vendor.example.com/problems/invalid-api-key", body.get("type").asText());
  }

  @Test
  void missingKeyIs401() throws Exception {
    Result result = call(transformer(0.0, queue()), null, null, VALID);
    assertEquals(401, result.response().statusCode());
    assertEquals("INVALID_API_KEY", mapper.readTree(result.response().body()).get("code").asText());
  }

  @Test
  void invalidBodyIs400InvalidRequest() throws Exception {
    Result result =
        call(
            transformer(0.0, queue()),
            "secret",
            null,
            "{\"loanAmount\":-5,\"loanTermInMonths\":12,\"riskBand\":\"LOW\"}");
    assertEquals(400, result.response().statusCode());
    JsonNode body = mapper.readTree(result.response().body());
    assertEquals("INVALID_REQUEST", body.get("code").asText());
    assertTrue(
        result
            .response()
            .headers()
            .firstValue("Content-Type")
            .orElse("")
            .startsWith("application/problem+json"));
  }

  @Test
  void aboveMaximumIs422() throws Exception {
    Result result =
        call(
            transformer(0.0, queue(0.99)),
            "secret",
            null,
            "{\"loanAmount\":2000000001,\"loanTermInMonths\":480,\"riskBand\":\"HIGH\"}");
    assertEquals(422, result.response().statusCode());
    JsonNode body = mapper.readTree(result.response().body());
    assertEquals("AMOUNT_ABOVE_MAXIMUM", body.get("code").asText());
    assertEquals("Amount above maximum", body.get("title").asText());
    assertEquals("Please contact customer support.", body.get("detail").asText());
    assertEquals(
        "https://vendor.example.com/problems/amount-above-maximum", body.get("type").asText());
  }

  @Test
  void chaosServerErrorIs500SimulatedFailure() throws Exception {
    Result result = call(transformer(1.0, queue(0.0, 0.0)), "secret", null, VALID);
    assertEquals(500, result.response().statusCode());
    assertEquals(
        "SIMULATED_FAILURE", mapper.readTree(result.response().body()).get("code").asText());
  }

  @Test
  void chaosUnavailableIs503SimulatedFailure() throws Exception {
    Result result = call(transformer(1.0, queue(0.0, 0.5)), "secret", null, VALID);
    assertEquals(503, result.response().statusCode());
    assertEquals(
        "SIMULATED_FAILURE", mapper.readTree(result.response().body()).get("code").asText());
  }

  @Test
  void chaosTooSlowIs504AfterTimeoutDelay() throws Exception {
    Result result = call(transformer(1.0, queue(0.0, 0.99)), "secret", null, VALID);
    assertEquals(504, result.response().statusCode());
    assertEquals(
        "SIMULATED_FAILURE", mapper.readTree(result.response().body()).get("code").asText());
    assertTrue(result.elapsedMs() >= 200, "elapsed " + result.elapsedMs());
  }

  @Test
  void serviceLoaderFindsTransformer() {
    var found =
        ServiceLoader.load(Extension.class).stream()
            .map(ServiceLoader.Provider::get)
            .filter(extension -> extension instanceof CommissionQuoteTransformer)
            .count();
    assertEquals(1L, found);
  }

  @Test
  void defaultConstructorUsesEnvironmentSettings() throws Exception {
    Result result = call(new CommissionQuoteTransformer(), "env-secret-key", null, VALID);
    assertEquals(200, result.response().statusCode());
  }
}
