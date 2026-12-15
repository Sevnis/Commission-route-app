package com.example.commissionquote;

import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.serverError;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.github.tomakehurst.wiremock.core.WireMockConfiguration;
import com.github.tomakehurst.wiremock.junit5.WireMockExtension;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

@SpringBootTest(
    properties = {
      "vendor.base-url=http://localhost:18082",
      "vendor.api-key=test-key",
      "vendor.retry.max-attempts=1",
      "vendor.circuit-breaker.window-size=2",
      "vendor.circuit-breaker.minimum-calls=2",
      "vendor.circuit-breaker.failure-rate-threshold=50",
      "vendor.circuit-breaker.open-duration=30s"
    })
@AutoConfigureMockMvc
@ActiveProfiles("test")
class CircuitBreakerIntegrationTest {
  private static final String BODY =
      "{\"loanAmount\":100000,\"loanTermInMonths\":12,\"riskBand\":\"LOW\"}";

  @RegisterExtension
  static WireMockExtension wiremock =
      WireMockExtension.newInstance().options(new WireMockConfiguration().port(18082)).build();

  @Autowired MockMvc mvc;

  @Test
  void opensCircuitAndReturns503WithRetryAfter() throws Exception {
    wiremock.resetAll();
    wiremock.stubFor(post("/api/v1/commission-quotes").willReturn(serverError()));
    for (int i = 0; i < 2; i++) {
      mvc.perform(
              MockMvcRequestBuilders.post("/api/v1/quotes")
                  .contentType(MediaType.APPLICATION_JSON)
                  .content(BODY))
          .andExpect(status().isBadGateway())
          .andExpect(jsonPath("$.code").value("VENDOR_ERROR"));
    }
    mvc.perform(
            MockMvcRequestBuilders.post("/api/v1/quotes")
                .contentType(MediaType.APPLICATION_JSON)
                .content(BODY))
        .andExpect(status().isServiceUnavailable())
        .andExpect(header().string("Retry-After", "30"))
        .andExpect(jsonPath("$.code").value("VENDOR_UNAVAILABLE"));
    wiremock.verify(2, postRequestedFor(urlEqualTo("/api/v1/commission-quotes")));
  }
}
