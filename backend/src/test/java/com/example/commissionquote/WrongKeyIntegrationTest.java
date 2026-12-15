package com.example.commissionquote;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.http.HttpResponse;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.test.context.ActiveProfiles;
import org.testcontainers.junit.jupiter.Testcontainers;

/** T9 AC-15: backend configured with a wrong vendor key. */
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = "vendor.api-key=wrong-key-123")
@ActiveProfiles("test")
@ExtendWith(OutputCaptureExtension.class)
class WrongKeyIntegrationTest extends VendorMockTestBase {

  @Test
  void ac15_wrongKeyOneVendorCallAndKeyNeverLogged(CapturedOutput output) throws Exception {
    int before = journalCount();
    HttpResponse<String> response = postQuote(validBody(25_000_000, 72, "LOW"));
    assertEquals(502, response.statusCode());
    assertEquals("VENDOR_AUTH_FAILED", json(response).get("code").stringValue());
    assertEquals(before + 1, journalCount());
    assertTrue(output.getAll().contains("vendor.auth.failed"));
    assertFalse(output.getAll().contains("wrong-key-123"));
  }
}
