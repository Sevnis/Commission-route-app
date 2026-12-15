package com.example.commissionquote.vendor;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.equalToJson;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.serverError;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.example.commissionquote.domain.CallContext;
import com.example.commissionquote.domain.QuoteRequest;
import com.example.commissionquote.domain.RiskBand;
import com.example.commissionquote.domain.VendorException;
import com.example.commissionquote.domain.VendorException.FailureType;
import com.example.commissionquote.domain.VendorResult;
import com.github.tomakehurst.wiremock.core.WireMockConfiguration;
import com.github.tomakehurst.wiremock.junit5.WireMockExtension;
import com.github.tomakehurst.wiremock.stubbing.Scenario;
import java.io.IOException;
import java.math.BigDecimal;
import java.net.ConnectException;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.client.MockClientHttpResponse;
import tools.jackson.databind.ObjectMapper;

class VendorClientTest {
  private static final UUID RECORD_ID = UUID.fromString("7f3c2a9e-5d41-4b8a-9c1e-2a6f0d9b4e11");
  private static final CallContext CONTEXT = new CallContext("corr-12345678", RECORD_ID);
  private static final QuoteRequest REQUEST =
      new QuoteRequest(25_000_000L, 60, RiskBand.LOW, "APP-9");
  private static final String OK_BODY =
      "{\"quoteId\":\"Q-1\",\"commissionRate\":0.01,\"totalCommission\":250000}";

  @RegisterExtension
  static WireMockExtension wiremock =
      WireMockExtension.newInstance().options(new WireMockConfiguration().port(18083)).build();

  private static VendorProperties properties(
      String baseUrl, Duration readTimeout, int maxAttempts, int window, int minimum) {
    return new VendorProperties(
        baseUrl,
        "test-key",
        Duration.ofSeconds(1),
        readTimeout,
        new VendorProperties.Retry(
            maxAttempts, Duration.ofMillis(10), new BigDecimal("1.0"), new BigDecimal("0.0")),
        new VendorProperties.CircuitBreaker(
            window, minimum, new BigDecimal("50"), Duration.ofSeconds(30), 1));
  }

  private static VendorClient client(Duration readTimeout, int maxAttempts) {
    return new VendorClient(
        properties("http://localhost:18083", readTimeout, maxAttempts, 20, 20), new ObjectMapper());
  }

  @BeforeEach
  void reset() {
    wiremock.resetAll();
  }

  private static VendorException failureOf(VendorClient client) {
    return assertThrows(VendorException.class, () -> client.requestQuote(REQUEST, CONTEXT));
  }

  @Test
  void successSendsContractBodyAndHeaders() {
    wiremock.stubFor(
        post("/api/v1/commission-quotes")
            .withHeader("api-key", equalTo("test-key"))
            .withRequestBody(
                equalToJson(
                    "{\"loanAmount\":25000000,\"loanTermInMonths\":60,\"riskBand\":\"LOW\"}"))
            .willReturn(okJson(OK_BODY)));

    VendorResult result = client(Duration.ofSeconds(1), 1).requestQuote(REQUEST, CONTEXT);

    VendorResult.Quoted quoted = assertInstanceOf(VendorResult.Quoted.class, result);
    assertEquals("Q-1", quoted.quoteId());
    assertEquals(250_000L, quoted.totalCommissionCents());
    wiremock.verify(
        postRequestedFor(urlEqualTo("/api/v1/commission-quotes"))
            .withHeader("Idempotency-Key", equalTo(RECORD_ID.toString()))
            .withHeader("X-Correlation-ID", equalTo("corr-12345678")));
  }

  @Test
  void successWithoutCorrelationIdOmitsHeader() {
    wiremock.stubFor(post("/api/v1/commission-quotes").willReturn(okJson(OK_BODY)));
    VendorResult result =
        client(Duration.ofSeconds(1), 1).requestQuote(REQUEST, new CallContext(null, RECORD_ID));
    assertInstanceOf(VendorResult.Quoted.class, result);
  }

  @Test
  void extraVendorFieldsAreIgnored() {
    wiremock.stubFor(
        post("/api/v1/commission-quotes")
            .willReturn(
                okJson(
                    "{\"quoteId\":\"Q-9\",\"commissionRate\":0.02,\"totalCommission\":5,"
                        + "\"unexpected\":\"ignored\"}")));
    VendorResult result = client(Duration.ofSeconds(1), 1).requestQuote(REQUEST, CONTEXT);
    assertEquals(5L, assertInstanceOf(VendorResult.Quoted.class, result).totalCommissionCents());
  }

  @Test
  void aboveMaximum422MapsByCode() {
    wiremock.stubFor(
        post("/api/v1/commission-quotes")
            .willReturn(
                aResponse()
                    .withStatus(422)
                    .withHeader("Content-Type", "application/problem+json")
                    .withBody(
                        "{\"type\":\"https://vendor.example.com/problems/amount-above-maximum\","
                            + "\"title\":\"Amount above maximum\",\"status\":422,"
                            + "\"detail\":\"Please contact customer support.\","
                            + "\"code\":\"AMOUNT_ABOVE_MAXIMUM\"}")));
    VendorResult result = client(Duration.ofSeconds(1), 3).requestQuote(REQUEST, CONTEXT);
    assertInstanceOf(VendorResult.AboveMaximum.class, result);
    wiremock.verify(1, postRequestedFor(urlEqualTo("/api/v1/commission-quotes")));
  }

  @Test
  void other422IsRejectedAndNotRetried() {
    wiremock.stubFor(
        post("/api/v1/commission-quotes")
            .willReturn(aResponse().withStatus(422).withBody("{\"code\":\"OTHER\"}")));
    VendorException failure = failureOf(client(Duration.ofSeconds(1), 3));
    assertEquals(FailureType.REJECTED, failure.type());
    assertEquals(422, failure.status());
    wiremock.verify(1, postRequestedFor(urlEqualTo("/api/v1/commission-quotes")));
  }

  @Test
  void auth401IsNotRetried() {
    wiremock.stubFor(post("/api/v1/commission-quotes").willReturn(aResponse().withStatus(401)));
    VendorException failure = failureOf(client(Duration.ofSeconds(1), 3));
    assertEquals(FailureType.AUTH, failure.type());
    wiremock.verify(1, postRequestedFor(urlEqualTo("/api/v1/commission-quotes")));
  }

  @Test
  void forbidden403IsAuth() {
    wiremock.stubFor(post("/api/v1/commission-quotes").willReturn(aResponse().withStatus(403)));
    assertEquals(FailureType.AUTH, failureOf(client(Duration.ofSeconds(1), 1)).type());
  }

  @Test
  void rejected400IsNotRetried() {
    wiremock.stubFor(post("/api/v1/commission-quotes").willReturn(aResponse().withStatus(400)));
    VendorException failure = failureOf(client(Duration.ofSeconds(1), 3));
    assertEquals(FailureType.REJECTED, failure.type());
    wiremock.verify(1, postRequestedFor(urlEqualTo("/api/v1/commission-quotes")));
  }

  @Test
  void serverErrorRetriesToMaxAttempts() {
    wiremock.stubFor(post("/api/v1/commission-quotes").willReturn(serverError()));
    VendorException failure = failureOf(client(Duration.ofSeconds(1), 3));
    assertEquals(FailureType.SERVER_ERROR, failure.type());
    assertEquals(500, failure.status());
    wiremock.verify(3, postRequestedFor(urlEqualTo("/api/v1/commission-quotes")));
  }

  @Test
  void failsTwiceThenSucceeds() {
    wiremock.stubFor(
        post("/api/v1/commission-quotes")
            .inScenario("retry-then-ok")
            .whenScenarioStateIs(Scenario.STARTED)
            .willSetStateTo("second")
            .willReturn(serverError()));
    wiremock.stubFor(
        post("/api/v1/commission-quotes")
            .inScenario("retry-then-ok")
            .whenScenarioStateIs("second")
            .willSetStateTo("third")
            .willReturn(aResponse().withStatus(503)));
    wiremock.stubFor(
        post("/api/v1/commission-quotes")
            .inScenario("retry-then-ok")
            .whenScenarioStateIs("third")
            .willReturn(okJson(OK_BODY)));

    VendorResult result = client(Duration.ofSeconds(1), 3).requestQuote(REQUEST, CONTEXT);
    assertInstanceOf(VendorResult.Quoted.class, result);
    wiremock.verify(3, postRequestedFor(urlEqualTo("/api/v1/commission-quotes")));
  }

  @Test
  void slowVendorTimesOutAndRetries() {
    wiremock.stubFor(
        post("/api/v1/commission-quotes")
            .willReturn(aResponse().withStatus(200).withFixedDelay(2_000).withBody(OK_BODY)));
    VendorException failure = failureOf(client(Duration.ofMillis(200), 2));
    assertEquals(FailureType.TIMEOUT, failure.type());
    wiremock.verify(2, postRequestedFor(urlEqualTo("/api/v1/commission-quotes")));
  }

  @Test
  void vendorReturned504IsTimeoutAndRetried() {
    wiremock.stubFor(post("/api/v1/commission-quotes").willReturn(aResponse().withStatus(504)));
    VendorException failure = failureOf(client(Duration.ofSeconds(1), 2));
    assertEquals(FailureType.TIMEOUT, failure.type());
    wiremock.verify(2, postRequestedFor(urlEqualTo("/api/v1/commission-quotes")));
  }

  @Test
  void other5xxIsServerErrorWithoutRetry() {
    wiremock.stubFor(post("/api/v1/commission-quotes").willReturn(aResponse().withStatus(501)));
    VendorException failure = failureOf(client(Duration.ofSeconds(1), 3));
    assertEquals(FailureType.SERVER_ERROR, failure.type());
    wiremock.verify(1, postRequestedFor(urlEqualTo("/api/v1/commission-quotes")));
  }

  @Test
  void connectionRefusedIsUnreachableAndRetried() {
    VendorClient unreachable =
        new VendorClient(
            properties("http://localhost:18099", Duration.ofSeconds(1), 2, 20, 20),
            new ObjectMapper());
    VendorException failure = failureOf(unreachable);
    assertEquals(FailureType.UNREACHABLE, failure.type());
  }

  @Test
  void malformed200BodyIsInvalidResponseAndNotRetried() {
    wiremock.stubFor(post("/api/v1/commission-quotes").willReturn(okJson("{not-json")));
    VendorException failure = failureOf(client(Duration.ofSeconds(1), 3));
    assertEquals(FailureType.INVALID_RESPONSE, failure.type());
    wiremock.verify(1, postRequestedFor(urlEqualTo("/api/v1/commission-quotes")));
  }

  @Test
  void impossible200ValuesAreInvalidResponses() {
    String[] bodies = {
      "{\"quoteId\":\"\",\"commissionRate\":0.01,\"totalCommission\":1}",
      "{\"quoteId\":\"Q\",\"commissionRate\":1.5,\"totalCommission\":1}",
      "{\"quoteId\":\"Q\",\"commissionRate\":-0.1,\"totalCommission\":1}",
      "{\"quoteId\":\"Q\",\"commissionRate\":0.01,\"totalCommission\":-1}",
      "{\"quoteId\":\"Q\",\"totalCommission\":1}",
      "{\"quoteId\":\"Q\",\"commissionRate\":0.01}",
      "null",
      "{\"commissionRate\":0.01,\"totalCommission\":1}"
    };
    for (String body : bodies) {
      wiremock.resetAll();
      wiremock.stubFor(post("/api/v1/commission-quotes").willReturn(okJson(body)));
      VendorException failure = failureOf(client(Duration.ofSeconds(1), 1));
      assertEquals(FailureType.INVALID_RESPONSE, failure.type(), body);
    }
  }

  @Test
  void circuitOpensAfterMinimumFailures() {
    wiremock.stubFor(post("/api/v1/commission-quotes").willReturn(serverError()));
    VendorClient impatient =
        new VendorClient(
            properties("http://localhost:18083", Duration.ofSeconds(1), 1, 2, 2),
            new ObjectMapper());
    assertEquals(FailureType.SERVER_ERROR, failureOf(impatient).type());
    assertEquals(FailureType.SERVER_ERROR, failureOf(impatient).type());
    assertEquals(FailureType.CIRCUIT_OPEN, failureOf(impatient).type());
    wiremock.verify(2, postRequestedFor(urlEqualTo("/api/v1/commission-quotes")));
  }

  @Test
  void retryAndBreakerPredicatesMatchSpecMatrix() {
    assertTrue(VendorClient.isRetryable(new VendorException(FailureType.TIMEOUT, null, "x")));
    assertTrue(VendorClient.isRetryable(new VendorException(FailureType.UNREACHABLE, null, "x")));
    assertTrue(VendorClient.isRetryable(new VendorException(FailureType.SERVER_ERROR, 503, "x")));
    assertTrue(!VendorClient.isRetryable(new VendorException(FailureType.SERVER_ERROR, 501, "x")));
    assertTrue(!VendorClient.isRetryable(new VendorException(FailureType.SERVER_ERROR, null, "x")));
    assertTrue(
        !VendorClient.isRetryable(new VendorException(FailureType.INVALID_RESPONSE, 200, "x")));
    assertTrue(!VendorClient.isRetryable(new VendorException(FailureType.AUTH, 401, "x")));
    assertTrue(!VendorClient.isRetryable(new VendorException(FailureType.REJECTED, 400, "x")));
    assertTrue(!VendorClient.isRetryable(new VendorException(FailureType.CIRCUIT_OPEN, null, "x")));

    assertTrue(
        VendorClient.isCountedByBreaker(new VendorException(FailureType.TIMEOUT, null, "x")));
    assertTrue(
        VendorClient.isCountedByBreaker(new VendorException(FailureType.UNREACHABLE, null, "x")));
    assertTrue(
        VendorClient.isCountedByBreaker(new VendorException(FailureType.SERVER_ERROR, 501, "x")));
    assertTrue(
        VendorClient.isCountedByBreaker(
            new VendorException(FailureType.INVALID_RESPONSE, 200, "x")));
    assertTrue(!VendorClient.isCountedByBreaker(new VendorException(FailureType.AUTH, 401, "x")));
    assertTrue(
        !VendorClient.isCountedByBreaker(new VendorException(FailureType.REJECTED, 400, "x")));
    assertTrue(
        !VendorClient.isCountedByBreaker(new VendorException(FailureType.CIRCUIT_OPEN, null, "x")));
  }

  @Test
  void unexpectedStatusIsInvalidResponse() {
    wiremock.stubFor(post("/api/v1/commission-quotes").willReturn(aResponse().withStatus(302)));
    VendorException failure = failureOf(client(Duration.ofSeconds(1), 3));
    assertEquals(FailureType.INVALID_RESPONSE, failure.type());
    assertEquals(302, failure.status());
    wiremock.verify(1, postRequestedFor(urlEqualTo("/api/v1/commission-quotes")));
  }

  @Test
  void unparseable422BodyIsRejected() {
    wiremock.stubFor(
        post("/api/v1/commission-quotes").willReturn(aResponse().withStatus(422).withBody("nope")));
    assertEquals(FailureType.REJECTED, failureOf(client(Duration.ofSeconds(1), 1)).type());
  }

  @Test
  void null422BodyIsRejected() {
    wiremock.stubFor(
        post("/api/v1/commission-quotes").willReturn(aResponse().withStatus(422).withBody("null")));
    assertEquals(FailureType.REJECTED, failureOf(client(Duration.ofSeconds(1), 1)).type());
  }

  @Test
  void runtimeFailureInsideAttemptIsUnreachable() {
    VendorException failure =
        assertThrows(
            VendorException.class,
            () ->
                client(Duration.ofSeconds(1), 1)
                    .requestQuote(REQUEST, new CallContext("corr-12345678", null)));
    assertEquals(FailureType.UNREACHABLE, failure.type());
  }

  @Test
  void classifyAccessFailureCoversTimeoutConnectInterruptedAndGeneric() {
    assertEquals(
        FailureType.TIMEOUT,
        VendorClient.classifyAccessFailure(new RuntimeException(new HttpTimeoutException("t")))
            .type());
    assertEquals(
        FailureType.UNREACHABLE,
        VendorClient.classifyAccessFailure(new RuntimeException(new ConnectException("c"))).type());
    try {
      VendorException interrupted =
          VendorClient.classifyAccessFailure(new RuntimeException(new InterruptedException("i")));
      assertEquals(FailureType.UNREACHABLE, interrupted.type());
      assertTrue(Thread.currentThread().isInterrupted());
    } finally {
      Thread.interrupted();
    }
    assertEquals(
        FailureType.UNREACHABLE,
        VendorClient.classifyAccessFailure(new IllegalStateException("x")).type());
  }

  @Test
  void readBodyFailureIsInvalidResponse() {
    java.io.InputStream throwing =
        new java.io.InputStream() {
          @Override
          public int read() throws IOException {
            throw new IOException("boom");
          }
        };
    MockClientHttpResponse response = new MockClientHttpResponse(throwing, HttpStatus.OK);
    VendorException failure =
        assertThrows(VendorException.class, () -> VendorClient.readBody(response));
    assertEquals(FailureType.INVALID_RESPONSE, failure.type());
  }
}
