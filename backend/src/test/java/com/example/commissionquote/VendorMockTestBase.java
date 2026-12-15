package com.example.commissionquote;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Objects;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.utility.DockerImageName;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/** Shared T9 harness: one dockerised vendor-mock container for all subclasses. */
abstract class VendorMockTestBase {

  protected static final ObjectMapper MAPPER = new ObjectMapper();
  protected static final HttpClient HTTP = HttpClient.newHttpClient();
  protected static final String API_KEY = "test-key";

  // Singleton container for the whole test JVM: started lazily by the
  // DynamicPropertySource supplier (and direct mock helpers), never stopped
  // between classes (Ryuk reaps it at JVM exit). A per-class @Container
  // restart races Spring context creation and hands later classes a stale port.
  protected static final GenericContainer<?> MOCK = newMockContainer("0");

  protected static synchronized void ensureMockStarted() {
    if (!MOCK.isRunning()) {
      MOCK.start();
    }
  }

  @LocalServerPort protected int serverPort;

  // The vendor-mock image must exist first: docker compose build vendor-mock
  // (created by vendor-mock/Dockerfile; compose image name below).
  protected static GenericContainer<?> newMockContainer(String failureRate) {
    return new GenericContainer<>(DockerImageName.parse("commission-quote-app-vendor-mock:latest"))
        .withExposedPorts(8080)
        .withEnv("MOCK_FAILURE_RATE", failureRate)
        .withEnv("VENDOR_API_KEY", API_KEY)
        .waitingFor(
            Wait.forHttp("/__admin/health")
                .forPort(8080)
                .withStartupTimeout(Duration.ofMinutes(5)));
  }

  @DynamicPropertySource
  static void vendorProperties(DynamicPropertyRegistry registry) {
    registry.add(
        "vendor.base-url",
        () -> {
          ensureMockStarted();
          return "http://127.0.0.1:" + MOCK.getMappedPort(8080);
        });
  }

  protected static String validBody(long cents, int termMonths, String riskBand) {
    return "{\"loanAmount\":"
        + cents
        + ",\"loanTermInMonths\":"
        + termMonths
        + ",\"riskBand\":\""
        + riskBand
        + "\"}";
  }

  protected HttpResponse<String> postQuote(String body) throws Exception {
    return postQuote(body, null);
  }

  protected HttpResponse<String> postQuote(String body, String correlationId) throws Exception {
    var builder =
        HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + serverPort + "/api/v1/quotes"))
            .header("Content-Type", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8));
    if (correlationId != null) {
      builder.header("X-Correlation-Id", correlationId);
    }
    return HTTP.send(builder.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
  }

  protected HttpResponse<String> mockRequest(String method, String path, String jsonBody)
      throws Exception {
    return mockRequest(method, path, jsonBody, API_KEY);
  }

  protected HttpResponse<String> mockRequest(
      String method, String path, String jsonBody, String apiKey) throws Exception {
    ensureMockStarted();
    var builder =
        HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + MOCK.getMappedPort(8080) + path))
            .method(method, HttpRequest.BodyPublishers.ofString(jsonBody, StandardCharsets.UTF_8));
    if (apiKey != null) {
      builder.header("api-key", apiKey);
    }
    return HTTP.send(builder.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
  }

  protected JsonNode json(HttpResponse<String> response) throws Exception {
    return MAPPER.readTree(response.body());
  }

  protected int journalCount() throws Exception {
    JsonNode requests = json(mockRequest("GET", "/__admin/requests", "")).get("requests");
    return Objects.requireNonNull(requests, "requests").size();
  }

  protected String addStub(String stubJson) throws Exception {
    HttpResponse<String> response = mockRequest("POST", "/__admin/mappings", stubJson, null);
    assertEquals(201, response.statusCode(), "stub creation: " + response.body());
    return json(response).get("id").stringValue();
  }

  protected void deleteStub(String id) throws Exception {
    mockRequest("DELETE", "/__admin/mappings/" + id, "", null);
  }

  protected String priorityStub(String responseJson) {
    return "{\"priority\":1,\"request\":{\"method\":\"POST\","
        + "\"urlPath\":\"/api/v1/commission-quotes\"},\"response\":"
        + responseJson
        + "}";
  }
}
