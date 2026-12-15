package com.example.commissionquote;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.equalToJson;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.serverError;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static org.hamcrest.Matchers.matchesPattern;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.github.tomakehurst.wiremock.core.WireMockConfiguration;
import com.github.tomakehurst.wiremock.junit5.WireMockExtension;
import com.github.tomakehurst.wiremock.stubbing.Scenario;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

// Full-context tests over a real HTTP socket to a WireMock vendor stub (spec AC-01..13, AC-22).
@SpringBootTest(properties = {"vendor.base-url=http://localhost:18081", "vendor.api-key=test-key"})
@AutoConfigureMockMvc
@ActiveProfiles("test")
class QuoteApiIntegrationTest {
  private static final String OK_QUOTE =
      "{\"quoteId\":\"Q-0b9a6c1e\",\"commissionRate\":0.01,\"totalCommission\":250000}";
  private static final String VALID_BODY =
      "{\"loanAmount\":25000000,\"loanTermInMonths\":60,\"riskBand\":\"LOW\","
          + "\"applicationId\":\"APP-10482\"}";

  @RegisterExtension
  static WireMockExtension wiremock =
      WireMockExtension.newInstance().options(new WireMockConfiguration().port(18081)).build();

  @Autowired MockMvc mvc;

  @BeforeEach
  void reset() {
    wiremock.resetAll();
  }

  private static MockHttpServletRequestBuilder springPost(String body) {
    return MockMvcRequestBuilders.post("/api/v1/quotes")
        .contentType(MediaType.APPLICATION_JSON)
        .content(body);
  }

  private void stubOk() {
    wiremock.stubFor(post("/api/v1/commission-quotes").willReturn(okJson(OK_QUOTE)));
  }

  @Test
  void quotedReturnsFullContractShape() throws Exception {
    wiremock.stubFor(
        post("/api/v1/commission-quotes")
            .withHeader("api-key", equalTo("test-key"))
            .withHeader("X-Correlation-ID", equalTo("test-12345678"))
            .withRequestBody(
                equalToJson(
                    "{\"loanAmount\":25000000,\"loanTermInMonths\":60,\"riskBand\":\"LOW\"}"))
            .willReturn(okJson(OK_QUOTE)));

    mvc.perform(springPost(VALID_BODY).header("X-Correlation-ID", "test-12345678"))
        .andExpect(status().isOk())
        .andExpect(header().string("X-Correlation-ID", "test-12345678"))
        .andExpect(header().string("Cache-Control", "no-store"))
        .andExpect(jsonPath("$.recordId").isString())
        .andExpect(jsonPath("$.createdAt").isString())
        .andExpect(jsonPath("$.outcome").value("QUOTED"))
        .andExpect(jsonPath("$.message").value(nullValue()))
        .andExpect(jsonPath("$.applicationId").value("APP-10482"))
        .andExpect(jsonPath("$.loanAmount").value(25000000))
        .andExpect(jsonPath("$.loanTermInMonths").value(60))
        .andExpect(jsonPath("$.riskBand").value("LOW"))
        .andExpect(jsonPath("$.currency").value("AUD"))
        .andExpect(jsonPath("$.quoteId").value("Q-0b9a6c1e"))
        .andExpect(jsonPath("$.commissionRate").value(0.01))
        .andExpect(jsonPath("$.totalCommission").value(250000))
        .andExpect(jsonPath("$.correlationId").doesNotExist());
  }

  @Test
  void noCommissionOutcome() throws Exception {
    wiremock.stubFor(
        post("/api/v1/commission-quotes")
            .willReturn(
                okJson("{\"quoteId\":\"Q-7\",\"commissionRate\":0,\"totalCommission\":0}")));
    mvc.perform(springPost("{\"loanAmount\":19999,\"loanTermInMonths\":12,\"riskBand\":\"HIGH\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.outcome").value("NO_COMMISSION"))
        .andExpect(jsonPath("$.message").value("No commission payable"))
        .andExpect(jsonPath("$.quoteId").value("Q-7"))
        .andExpect(jsonPath("$.commissionRate").value(0))
        .andExpect(jsonPath("$.totalCommission").value(0))
        .andExpect(jsonPath("$.applicationId").value(nullValue()));
  }

  @Test
  void referredOutcomeFromVendor422() throws Exception {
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
    mvc.perform(
            springPost(
                "{\"loanAmount\":2000000001,\"loanTermInMonths\":480,\"riskBand\":\"HIGH\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.outcome").value("REFERRED_TO_SUPPORT"))
        .andExpect(jsonPath("$.message").value("Please contact customer support"))
        .andExpect(jsonPath("$.quoteId").value(nullValue()))
        .andExpect(jsonPath("$.commissionRate").value(nullValue()))
        .andExpect(jsonPath("$.totalCommission").value(nullValue()))
        .andExpect(jsonPath("$.loanAmount").value(2000000001));
  }

  @Test
  void backendDoesNotApplyItsOwnMoneyLimits() throws Exception {
    stubOk();
    mvc.perform(
            springPost("{\"loanAmount\":600000000,\"loanTermInMonths\":12,\"riskBand\":\"LOW\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.outcome").value("QUOTED"));
  }

  @Test
  void zeroAmountIsAcceptedAndSentToVendor() throws Exception {
    stubOk();
    mvc.perform(springPost("{\"loanAmount\":0,\"loanTermInMonths\":12,\"riskBand\":\"HIGH\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.loanAmount").value(0));
    wiremock.verify(1, postRequestedFor(urlEqualTo("/api/v1/commission-quotes")));
  }

  private void assertValidation(String body, String field) throws Exception {
    mvc.perform(springPost(body))
        .andExpect(status().isBadRequest())
        .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
        .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
        .andExpect(
            jsonPath("$.type").value("https://lending.example.com/problems/validation-failed"))
        .andExpect(jsonPath("$.title").value("Validation failed"))
        .andExpect(jsonPath("$.status").value(400))
        .andExpect(jsonPath("$.correlationId").isString())
        .andExpect(jsonPath("$.errors[0].field").value(field))
        .andExpect(jsonPath("$.errors[0].message").isString());
    wiremock.verify(0, postRequestedFor(urlEqualTo("/api/v1/commission-quotes")));
  }

  @Test
  void invalidAmounts() throws Exception {
    assertValidation(
        "{\"loanAmount\":-1,\"loanTermInMonths\":12,\"riskBand\":\"LOW\"}", "loanAmount");
    assertValidation("{\"loanTermInMonths\":12,\"riskBand\":\"LOW\"}", "loanAmount");
    assertValidation(
        "{\"loanAmount\":100.5,\"loanTermInMonths\":12,\"riskBand\":\"LOW\"}", "loanAmount");
    assertValidation(
        "{\"loanAmount\":\"10000\",\"loanTermInMonths\":12,\"riskBand\":\"LOW\"}", "loanAmount");
  }

  @Test
  void invalidTerms() throws Exception {
    assertValidation(
        "{\"loanAmount\":10000,\"loanTermInMonths\":11,\"riskBand\":\"LOW\"}", "loanTermInMonths");
    assertValidation(
        "{\"loanAmount\":10000,\"loanTermInMonths\":481,\"riskBand\":\"LOW\"}", "loanTermInMonths");
    assertValidation(
        "{\"loanAmount\":10000,\"loanTermInMonths\":36.5,\"riskBand\":\"LOW\"}",
        "loanTermInMonths");
    assertValidation("{\"loanAmount\":10000,\"riskBand\":\"LOW\"}", "loanTermInMonths");
  }

  @Test
  void invalidRiskBands() throws Exception {
    assertValidation(
        "{\"loanAmount\":10000,\"loanTermInMonths\":60,\"riskBand\":\"medium\"}", "riskBand");
    assertValidation(
        "{\"loanAmount\":10000,\"loanTermInMonths\":60,\"riskBand\":\"EXTREME\"}", "riskBand");
    assertValidation("{\"loanAmount\":10000,\"loanTermInMonths\":60,\"riskBand\":0}", "riskBand");
    assertValidation("{\"loanAmount\":10000,\"loanTermInMonths\":60}", "riskBand");
  }

  @Test
  void unknownFieldIsRejected() throws Exception {
    assertValidation(
        "{\"loanAmount\":10000,\"loanTermInMonths\":60,\"riskBand\":\"LOW\","
            + "\"loanAmnt\":10000}",
        "loanAmnt");
  }

  @Test
  void invalidApplicationIds() throws Exception {
    assertValidation(
        "{\"loanAmount\":10000,\"loanTermInMonths\":60,\"riskBand\":\"LOW\","
            + "\"applicationId\":\"\"}",
        "applicationId");
    assertValidation(
        "{\"loanAmount\":10000,\"loanTermInMonths\":60,\"riskBand\":\"LOW\","
            + "\"applicationId\":\"APP 1\"}",
        "applicationId");
    assertValidation(
        "{\"loanAmount\":10000,\"loanTermInMonths\":60,\"riskBand\":\"LOW\","
            + "\"applicationId\":\""
            + "a".repeat(51)
            + "\"}",
        "applicationId");
  }

  @Test
  void malformedJsonIsMalformedRequest() throws Exception {
    mvc.perform(springPost("{not-json"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("MALFORMED_REQUEST"))
        .andExpect(
            jsonPath("$.type").value("https://lending.example.com/problems/malformed-request"))
        .andExpect(jsonPath("$.errors").doesNotExist());
    wiremock.verify(0, postRequestedFor(urlEqualTo("/api/v1/commission-quotes")));
  }

  @Test
  void wrongContentTypeIs415() throws Exception {
    mvc.perform(
            MockMvcRequestBuilders.post("/api/v1/quotes")
                .contentType(MediaType.TEXT_PLAIN)
                .content("{}"))
        .andExpect(status().isUnsupportedMediaType())
        .andExpect(jsonPath("$.code").value("UNSUPPORTED_MEDIA_TYPE"));
  }

  @Test
  void wrongMethodIs405() throws Exception {
    mvc.perform(MockMvcRequestBuilders.get("/api/v1/quotes"))
        .andExpect(status().isMethodNotAllowed())
        .andExpect(jsonPath("$.code").value("METHOD_NOT_ALLOWED"));
  }

  @Test
  void unknownPathIs404() throws Exception {
    mvc.perform(MockMvcRequestBuilders.get("/definitely-not-here"))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("NOT_FOUND"));
  }

  @Test
  void invalidCorrelationHeaderIsReplaced() throws Exception {
    stubOk();
    mvc.perform(springPost(VALID_BODY).header("X-Correlation-ID", "bad id!"))
        .andExpect(status().isOk())
        .andExpect(header().string("X-Correlation-ID", matchesPattern("^[0-9a-f-]{36}$")));
  }

  @Test
  void vendor401Is502AuthFailedWithOneCall() throws Exception {
    wiremock.stubFor(
        post("/api/v1/commission-quotes")
            .willReturn(aResponse().withStatus(401).withBody("{\"code\":\"INVALID_API_KEY\"}")));
    mvc.perform(springPost(VALID_BODY))
        .andExpect(status().isBadGateway())
        .andExpect(jsonPath("$.code").value("VENDOR_AUTH_FAILED"));
    wiremock.verify(1, postRequestedFor(urlEqualTo("/api/v1/commission-quotes")));
  }

  @Test
  void vendor400Is502RejectedWithOneCall() throws Exception {
    wiremock.stubFor(post("/api/v1/commission-quotes").willReturn(aResponse().withStatus(400)));
    mvc.perform(springPost(VALID_BODY))
        .andExpect(status().isBadGateway())
        .andExpect(jsonPath("$.code").value("VENDOR_REJECTED_REQUEST"));
    wiremock.verify(1, postRequestedFor(urlEqualTo("/api/v1/commission-quotes")));
  }

  @Test
  void vendorAlways503Is502AfterThreeAttempts() throws Exception {
    wiremock.stubFor(post("/api/v1/commission-quotes").willReturn(serverError()));
    mvc.perform(springPost(VALID_BODY))
        .andExpect(status().isBadGateway())
        .andExpect(jsonPath("$.code").value("VENDOR_ERROR"));
    wiremock.verify(3, postRequestedFor(urlEqualTo("/api/v1/commission-quotes")));
  }

  @Test
  void vendorFailsTwiceThenSucceeds() throws Exception {
    wiremock.stubFor(
        post("/api/v1/commission-quotes")
            .inScenario("flaky")
            .whenScenarioStateIs(Scenario.STARTED)
            .willSetStateTo("second")
            .willReturn(serverError()));
    wiremock.stubFor(
        post("/api/v1/commission-quotes")
            .inScenario("flaky")
            .whenScenarioStateIs("second")
            .willSetStateTo("third")
            .willReturn(aResponse().withStatus(503)));
    wiremock.stubFor(
        post("/api/v1/commission-quotes")
            .inScenario("flaky")
            .whenScenarioStateIs("third")
            .willReturn(okJson(OK_QUOTE)));
    mvc.perform(springPost(VALID_BODY))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.outcome").value("QUOTED"));
    wiremock.verify(3, postRequestedFor(urlEqualTo("/api/v1/commission-quotes")));
  }

  @Test
  void vendorTooSlowIs504AfterThreeAttempts() throws Exception {
    wiremock.stubFor(
        post("/api/v1/commission-quotes")
            .willReturn(aResponse().withStatus(200).withFixedDelay(2_500).withBody(OK_QUOTE)));
    mvc.perform(springPost(VALID_BODY))
        .andExpect(status().isGatewayTimeout())
        .andExpect(jsonPath("$.code").value("VENDOR_TIMEOUT"));
    wiremock.verify(3, postRequestedFor(urlEqualTo("/api/v1/commission-quotes")));
  }
}
