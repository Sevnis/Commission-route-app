package com.example.commissionquote;

import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.commissionquote.domain.QuoteRecord;
import com.example.commissionquote.domain.QuoteRecorder;
import com.github.tomakehurst.wiremock.core.WireMockConfiguration;
import com.github.tomakehurst.wiremock.junit5.WireMockExtension;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

@SpringBootTest(properties = {"vendor.base-url=http://localhost:18084", "vendor.api-key=test-key"})
@AutoConfigureMockMvc
@ActiveProfiles("test")
class QuoteRecorderFailureIntegrationTest {
  private static final String SECRET_DETAIL = "recorder-secret-detail";

  @RegisterExtension
  static WireMockExtension wiremock =
      WireMockExtension.newInstance().options(new WireMockConfiguration().port(18084)).build();

  @Autowired MockMvc mvc;

  /** Replaces the logging recorder with a failing one. */
  @TestConfiguration
  static class FailingRecorderConfig {
    /** Returns a recorder that always fails. */
    @Bean
    @Primary
    QuoteRecorder failingRecorder() {
      return (QuoteRecord record) -> {
        throw new IllegalStateException(SECRET_DETAIL);
      };
    }
  }

  @Test
  void recordingFailureIs500WithoutInternalDetails() throws Exception {
    wiremock.resetAll();
    wiremock.stubFor(
        post("/api/v1/commission-quotes")
            .willReturn(
                okJson("{\"quoteId\":\"Q-1\",\"commissionRate\":0.01,\"totalCommission\":100}")));
    String body =
        mvc.perform(
                MockMvcRequestBuilders.post("/api/v1/quotes")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        "{\"loanAmount\":100000,\"loanTermInMonths\":12,\"riskBand\":\"LOW\"}"))
            .andExpect(status().isInternalServerError())
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.code").value("INTERNAL_ERROR"))
            .andExpect(jsonPath("$.detail").value("An unexpected error occurred."))
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertFalse(body.contains(SECRET_DETAIL), body);
  }
}
