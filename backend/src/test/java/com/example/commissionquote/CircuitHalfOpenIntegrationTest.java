package com.example.commissionquote;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.fail;

import java.net.http.HttpResponse;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.testcontainers.junit.jupiter.Testcontainers;
import tools.jackson.databind.JsonNode;

/** T9 AC-21: with a shortened open duration the circuit half-opens, trials succeed, it closes. */
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {
      "vendor.api-key=test-key",
      "vendor.circuit-breaker.window-size=20",
      "vendor.circuit-breaker.minimum-calls=20",
      "vendor.circuit-breaker.open-duration=300ms"
    })
@ActiveProfiles("test")
@DirtiesContext(classMode = DirtiesContext.ClassMode.BEFORE_EACH_TEST_METHOD)
class CircuitHalfOpenIntegrationTest extends VendorMockTestBase {

  private String stubId;

  @AfterEach
  void removeStub() throws Exception {
    if (stubId != null) {
      deleteStub(stubId);
      stubId = null;
    }
  }

  @Test
  void ac21_circuitClosesAfterShortenedOpenDuration() throws Exception {
    stubId =
        addStub(
            priorityStub(
                "{\"status\":503,\"jsonBody\":{\"code\":\"UPSTREAM_FAILURE\","
                    + "\"message\":\"down\"}}"));
    for (int i = 0; i < 7; i++) {
      postQuote(validBody(25_000_000, 72, "LOW"));
    }
    deleteStub(stubId);
    stubId = null;
    long deadline = System.currentTimeMillis() + 5000;
    while (System.currentTimeMillis() < deadline) {
      HttpResponse<String> trial = postQuote(validBody(25_000_000, 72, "LOW"));
      if (trial.statusCode() == 200) {
        JsonNode json = json(trial);
        assertEquals("QUOTED", json.get("outcome").stringValue());
        assertEquals(200, postQuote(validBody(25_000_000, 72, "LOW")).statusCode());
        return;
      }
      Thread.sleep(100);
    }
    fail("circuit did not close within 5s after open duration");
  }
}
