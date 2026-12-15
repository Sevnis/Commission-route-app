package com.example.commissionquote;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalManagementPort;
import org.springframework.boot.test.web.server.LocalServerPort;

/** Management server on its own port (spec doc 05 §5): probes, info, no metrics exposure. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ManagementEndpointsTest {

  @LocalManagementPort private int managementPort;

  @LocalServerPort private int serverPort;

  private final HttpClient http = HttpClient.newHttpClient();

  private HttpResponse<String> get(int port, String path) throws Exception {
    HttpRequest request =
        HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path)).GET().build();
    return http.send(request, HttpResponse.BodyHandlers.ofString());
  }

  @Test
  void livenessAndReadinessAreUpWithoutDetails() throws Exception {
    HttpResponse<String> liveness = get(managementPort, "/actuator/health/liveness");
    assertEquals(200, liveness.statusCode());
    assertTrue(liveness.body().contains("\"status\":\"UP\""), liveness.body());
    assertTrue(!liveness.body().contains("diskSpace"), liveness.body());

    HttpResponse<String> readiness = get(managementPort, "/actuator/health/readiness");
    assertEquals(200, readiness.statusCode());
    assertTrue(readiness.body().contains("\"status\":\"UP\""), readiness.body());
  }

  @Test
  void infoExposesBuildVersionAndGitCommit() throws Exception {
    HttpResponse<String> info = get(managementPort, "/actuator/info");
    assertEquals(200, info.statusCode());
    assertTrue(info.body().contains("\"build\""), info.body());
    assertTrue(info.body().contains("0.0.1-SNAPSHOT"), info.body());
    assertTrue(info.body().contains("\"git\""), info.body());
  }

  @Test
  void actuatorIsNotExposedOnApplicationPortOrMetricsEndpoints() throws Exception {
    assertEquals(404, get(serverPort, "/actuator/health").statusCode());
    assertEquals(404, get(managementPort, "/actuator/prometheus").statusCode());
    assertEquals(404, get(managementPort, "/actuator/metrics").statusCode());
  }
}
