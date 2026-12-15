package com.example.commissionquote;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.net.http.HttpResponse;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * T9 breaker arithmetic (AC-17, AC-19 counterpoint, AC-20) with a fresh context per test and the
 * default 30s open duration, so the open state is observable (AC-21 lives in
 * CircuitHalfOpenIntegrationTest with a shortened duration).
 */
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {
      "vendor.api-key=test-key",
      "vendor.circuit-breaker.window-size=20",
      "vendor.circuit-breaker.minimum-calls=20"
    })
@ActiveProfiles("test")
@DirtiesContext(classMode = DirtiesContext.ClassMode.BEFORE_EACH_TEST_METHOD)
class BreakerArithmeticIntegrationTest extends VendorMockTestBase {

  private String stubId;
  private int journalBefore;

  @BeforeEach
  void snapshotJournal() throws Exception {
    journalBefore = journalCount();
  }

  @AfterEach
  void removeStub() throws Exception {
    if (stubId != null) {
      deleteStub(stubId);
      stubId = null;
    }
  }

  private void always503() throws Exception {
    stubId =
        addStub(
            priorityStub(
                "{\"status\":503,\"jsonBody\":{\"code\":\"UPSTREAM_FAILURE\","
                    + "\"message\":\"down\"}}"));
  }

  private HttpResponse<String> quote() throws Exception {
    return postQuote(validBody(25_000_000, 72, "LOW"));
  }

  @Test
  void ac17_always503RetriesThreeTimesThen502() throws Exception {
    always503();
    HttpResponse<String> response = quote();
    assertEquals(502, response.statusCode());
    assertEquals("VENDOR_ERROR", json(response).get("code").stringValue());
    assertEquals(journalBefore + 3, journalCount());
  }

  @Test
  void ac19_successAfterFreshBreakerCostsOneCall() throws Exception {
    HttpResponse<String> response = quote();
    assertEquals(200, response.statusCode());
    assertEquals("QUOTED", json(response).get("outcome").stringValue());
    assertEquals(journalBefore + 1, journalCount());
  }

  @Test
  void ac20_exactlyTwentyVendorCallsBeforeBreakerOpens() throws Exception {
    always503();
    for (int i = 1; i <= 6; i++) {
      HttpResponse<String> response = quote();
      assertEquals(502, response.statusCode(), "request " + i);
      assertEquals("VENDOR_ERROR", json(response).get("code").stringValue(), "request " + i);
    }
    HttpResponse<String> seventh = quote();
    assertEquals(503, seventh.statusCode());
    assertEquals("VENDOR_UNAVAILABLE", json(seventh).get("code").stringValue());
    assertEquals("30", seventh.headers().firstValue("Retry-After").orElse(null));
    assertEquals(journalBefore + 20, journalCount());
  }
}
