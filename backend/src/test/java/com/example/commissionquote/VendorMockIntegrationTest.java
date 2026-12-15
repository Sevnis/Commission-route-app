package com.example.commissionquote;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.net.http.HttpResponse;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.junit.jupiter.SpringExtension;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Testcontainers;
import tools.jackson.databind.JsonNode;

/** T9 contract proof against the dockerised vendor-mock (AC-01..14, 16, 18, 19, 22). */
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = "vendor.api-key=test-key")
@ActiveProfiles("test")
@ExtendWith({SpringExtension.class, OutputCaptureExtension.class})
class VendorMockIntegrationTest extends VendorMockTestBase {

  private void assertRate(JsonNode json, String expectedRate) {
    assertEquals(
        0, json.get("commissionRate").decimalValue().compareTo(new BigDecimal(expectedRate)));
  }

  @Test
  void ac01_tenThousandMedium() throws Exception {
    HttpResponse<String> response = postQuote(validBody(1_000_000, 36, "MEDIUM"));
    assertEquals(200, response.statusCode());
    JsonNode json = json(response);
    assertEquals("QUOTED", json.get("outcome").stringValue());
    assertRate(json, "0.015");
    assertEquals(15000, json.get("totalCommission").intValue());
    assertTrue(json.get("quoteId").stringValue().startsWith("Q-"));
  }

  @Test
  void ac02_quarterMillionLow60() throws Exception {
    JsonNode json = json(postQuote(validBody(25_000_000, 60, "LOW")));
    assertEquals("QUOTED", json.get("outcome").stringValue());
    assertRate(json, "0.01");
    assertEquals(250000, json.get("totalCommission").intValue());
  }

  @Test
  void ac03_quarterMillionLow61() throws Exception {
    JsonNode json = json(postQuote(validBody(25_000_000, 61, "LOW")));
    assertEquals("QUOTED", json.get("outcome").stringValue());
    assertRate(json, "0.0125");
    assertEquals(312500, json.get("totalCommission").intValue());
  }

  @Test
  void ac04_halfUpRounding() throws Exception {
    JsonNode json = json(postQuote(validBody(20100, 12, "MEDIUM")));
    assertEquals("QUOTED", json.get("outcome").stringValue());
    assertEquals(302, json.get("totalCommission").intValue());
  }

  @Test
  void ac05_atMinimum() throws Exception {
    JsonNode json = json(postQuote(validBody(20000, 12, "LOW")));
    assertEquals("QUOTED", json.get("outcome").stringValue());
    assertEquals(200, json.get("totalCommission").intValue());
  }

  @Test
  void ac06_belowMinimumNoCommission() throws Exception {
    JsonNode json = json(postQuote(validBody(19999, 12, "LOW")));
    assertEquals("NO_COMMISSION", json.get("outcome").stringValue());
    assertEquals(0, json.get("totalCommission").intValue());
  }

  @Test
  void ac07_zeroAmountNoCommission() throws Exception {
    JsonNode json = json(postQuote(validBody(0, 12, "HIGH")));
    assertEquals("NO_COMMISSION", json.get("outcome").stringValue());
    assertEquals(0, json.get("totalCommission").intValue());
  }

  @Test
  void ac08_twentyMillionQuotedByVendor() throws Exception {
    // Spec AC-08: the backend imposes no money limit (API-07); the vendor quotes
    // $20,000,000 at HIGH/>180m rate 0.0225, commission 45,000,000 cents.
    JsonNode json = json(postQuote(validBody(2_000_000_000L, 480, "HIGH")));
    assertEquals("QUOTED", json.get("outcome").stringValue());
    assertRate(json, "0.0225");
    assertEquals(45000000, json.get("totalCommission").intValue());
  }

  @Test
  void ac09_aboveTwentyMillionReferred() throws Exception {
    JsonNode json = json(postQuote(validBody(2_000_000_001L, 480, "HIGH")));
    assertEquals("REFERRED_TO_SUPPORT", json.get("outcome").stringValue());
    assertTrue(json.get("quoteId").isNull());
  }

  @Test
  void ac10_invalidAmountsRejectedWithoutVendorCall() throws Exception {
    int before = journalCount();
    String[] bodies = {
      "{\"loanAmount\":-1,\"loanTermInMonths\":72,\"riskBand\":\"LOW\"}",
      "{\"loanTermInMonths\":72,\"riskBand\":\"LOW\"}",
      "{\"loanAmount\":100.5,\"loanTermInMonths\":72,\"riskBand\":\"LOW\"}",
      "{\"loanAmount\":\"250000\",\"loanTermInMonths\":72,\"riskBand\":\"LOW\"}"
    };
    for (String body : bodies) {
      HttpResponse<String> response = postQuote(body);
      assertEquals(400, response.statusCode(), body);
      assertEquals("VALIDATION_FAILED", json(response).get("code").stringValue(), body);
    }
    assertEquals(before, journalCount());
  }

  @Test
  void ac11_invalidTermsRejectedWithoutVendorCall() throws Exception {
    int before = journalCount();
    String[] bodies = {
      "{\"loanAmount\":25000000,\"loanTermInMonths\":11,\"riskBand\":\"LOW\"}",
      "{\"loanAmount\":25000000,\"loanTermInMonths\":481,\"riskBand\":\"LOW\"}",
      "{\"loanAmount\":25000000,\"loanTermInMonths\":36.5,\"riskBand\":\"LOW\"}",
      "{\"loanAmount\":25000000,\"riskBand\":\"LOW\"}"
    };
    for (String body : bodies) {
      HttpResponse<String> response = postQuote(body);
      assertEquals(400, response.statusCode(), body);
      assertEquals("VALIDATION_FAILED", json(response).get("code").stringValue(), body);
    }
    assertEquals(before, journalCount());
  }

  @Test
  void ac12_invalidRiskBandsRejectedWithoutVendorCall() throws Exception {
    int before = journalCount();
    String[] bodies = {
      "{\"loanAmount\":25000000,\"loanTermInMonths\":72,\"riskBand\":\"medium\"}",
      "{\"loanAmount\":25000000,\"loanTermInMonths\":72,\"riskBand\":\"EXTREME\"}",
      "{\"loanAmount\":25000000,\"loanTermInMonths\":72,\"riskBand\":0}",
      "{\"loanAmount\":25000000,\"loanTermInMonths\":72}"
    };
    for (String body : bodies) {
      HttpResponse<String> response = postQuote(body);
      assertEquals(400, response.statusCode(), body);
      assertEquals("VALIDATION_FAILED", json(response).get("code").stringValue(), body);
    }
    assertEquals(before, journalCount());
  }

  @Test
  void ac13_unknownFieldAndMalformedJson() throws Exception {
    HttpResponse<String> unknown =
        postQuote(
            "{\"loanAmount\":25000000,\"loanTermInMonths\":72,"
                + "\"riskBand\":\"LOW\",\"loanAmnt\":1}");
    assertEquals(400, unknown.statusCode());
    assertEquals("VALIDATION_FAILED", json(unknown).get("code").stringValue());

    HttpResponse<String> malformed = postQuote("{not json");
    assertEquals(400, malformed.statusCode());
    assertEquals("MALFORMED_REQUEST", json(malformed).get("code").stringValue());
  }

  @Test
  void ac14_mockRejectsMissingOrWrongKey() throws Exception {
    String body = "{\"loanAmount\":25000000,\"loanTermInMonths\":72,\"riskBand\":\"LOW\"}";
    HttpResponse<String> noKey = mockRequest("POST", "/api/v1/commission-quotes", body, null);
    assertEquals(401, noKey.statusCode());
    assertEquals("INVALID_API_KEY", json(noKey).get("code").stringValue());

    HttpResponse<String> wrongKey = mockRequest("POST", "/api/v1/commission-quotes", body, "nope");
    assertEquals(401, wrongKey.statusCode());
    assertEquals("INVALID_API_KEY", json(wrongKey).get("code").stringValue());
  }

  @Test
  void ac16_vendorFailsTwiceThenSucceedsWithThreeCalls() throws Exception {
    String first =
        "{\"priority\":1,\"scenarioName\":\"t9-fail-twice\",\"requiredScenarioState\":\"Started\","
            + "\"newScenarioState\":\"once\",\"request\":{\"method\":\"POST\","
            + "\"urlPath\":\"/api/v1/commission-quotes\"},\"response\":{\"status\":503}}";
    String second =
        "{\"priority\":1,\"scenarioName\":\"t9-fail-twice\",\"requiredScenarioState\":\"once\","
            + "\"newScenarioState\":\"twice\",\"request\":{\"method\":\"POST\","
            + "\"urlPath\":\"/api/v1/commission-quotes\"},\"response\":{\"status\":503}}";
    String firstId = addStub(first);
    String secondId = addStub(second);
    try {
      int before = journalCount();
      HttpResponse<String> response = postQuote(validBody(25_000_000, 72, "LOW"));
      assertEquals(200, response.statusCode());
      assertEquals("QUOTED", json(response).get("outcome").stringValue());
      assertEquals(before + 3, journalCount());
    } finally {
      deleteStub(firstId);
      deleteStub(secondId);
    }
  }

  @Test
  void ac18_realTimeoutThreeAttemptsUnderTwelveSeconds() throws Exception {
    String delayed =
        priorityStub(
            "{\"status\":200,\"fixedDelayMilliseconds\":4000,\"jsonBody\":{\"quoteId\":\"Q-slow\","
                + "\"commissionRate\":0.01,\"totalCommission\":1}}");
    String id = addStub(delayed);
    try {
      final int before = journalCount();
      long startNanos = System.nanoTime();
      HttpResponse<String> response = postQuote(validBody(25_000_000, 72, "LOW"));
      long elapsedMs = (System.nanoTime() - startNanos) / 1_000_000;
      assertEquals(504, response.statusCode());
      assertEquals("VENDOR_TIMEOUT", json(response).get("code").stringValue());
      assertTrue(elapsedMs < 12_000, "elapsedMs=" + elapsedMs);
      assertEquals(before + 3, journalCount());
    } finally {
      deleteStub(id);
    }
  }

  @Test
  void ac19_vendor400RejectedWithOneCall() throws Exception {
    String id =
        addStub(
            priorityStub(
                "{\"status\":400,\"jsonBody\":{\"code\":\"INVALID_REQUEST\","
                    + "\"message\":\"bad request\"}}"));
    try {
      int before = journalCount();
      HttpResponse<String> response = postQuote(validBody(25_000_000, 72, "LOW"));
      assertEquals(502, response.statusCode());
      assertEquals("VENDOR_REJECTED_REQUEST", json(response).get("code").stringValue());
      assertEquals(before + 1, journalCount());
    } finally {
      deleteStub(id);
    }
  }

  @Test
  void ac22_correlationEchoedToCallerLogAndVendor(CapturedOutput output) throws Exception {
    final int before = journalCount();
    HttpResponse<String> response = postQuote(validBody(25_000_000, 72, "LOW"), "t9-corr-42");
    assertEquals(200, response.statusCode());
    // Contract: the correlation ID travels in the X-Correlation-ID header only (not the body).
    assertEquals("t9-corr-42", response.headers().firstValue("X-Correlation-Id").orElse(null));
    assertTrue(output.getAll().contains("t9-corr-42"), "backend log carries the correlation ID");

    JsonNode requests = json(mockRequest("GET", "/__admin/requests", "")).get("requests");
    String seen = null;
    for (JsonNode entry : requests) {
      JsonNode request = entry.get("request");
      JsonNode headers = request == null ? null : request.get("headers");
      if (headers == null) {
        continue;
      }
      for (Map.Entry<String, JsonNode> field : headers.properties()) {
        if (!field.getKey().equalsIgnoreCase("X-Correlation-Id")) {
          continue;
        }
        JsonNode value = field.getValue();
        String candidate;
        if (value.isArray() && !value.isEmpty()) {
          candidate = value.get(0).stringValue();
        } else if (value.isObject() && value.has("values")) {
          candidate = value.get("values").get(0).stringValue();
        } else {
          candidate = value.stringValue();
        }
        // The singleton container's journal accumulates earlier tests' requests;
        // only our correlation ID proves the vendor saw this request.
        if ("t9-corr-42".equals(candidate)) {
          seen = candidate;
        }
      }
    }
    assertEquals("t9-corr-42", seen);
    assertTrue(journalCount() > before);
    assertNotNull(response.body());
  }

  @Test
  void chaosFailureRateOneFailsDirectVendorCalls() throws Exception {
    try (GenericContainer<?> chaos = newMockContainer("1")) {
      chaos.start();
      for (int i = 0; i < 3; i++) {
        var request =
            java.net.http.HttpRequest.newBuilder(
                    java.net.URI.create(
                        "http://127.0.0.1:"
                            + chaos.getMappedPort(8080)
                            + "/api/v1/commission-quotes"))
                .header("Content-Type", "application/json")
                .header("api-key", API_KEY)
                .POST(
                    java.net.http.HttpRequest.BodyPublishers.ofString(
                        validBody(25_000_000, 72, "LOW")))
                .build();
        HttpResponse<String> response =
            HTTP.send(
                request,
                HttpResponse.BodyHandlers.ofString(java.nio.charset.StandardCharsets.UTF_8));
        assertTrue(response.statusCode() != 200, "chaos call " + i + " unexpectedly succeeded");
      }
    }
  }
}
