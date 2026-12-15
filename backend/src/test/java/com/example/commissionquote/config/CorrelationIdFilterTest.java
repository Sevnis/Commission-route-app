package com.example.commissionquote.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import jakarta.servlet.FilterChain;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Pattern;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class CorrelationIdFilterTest {
  private static final Pattern UUID_SHAPE =
      Pattern.compile("^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$");

  private final CorrelationIdFilter filter = new CorrelationIdFilter();

  @AfterEach
  void tearDown() {
    MDC.remove("correlationId");
  }

  private MockHttpServletResponse run(String headerValue) throws Exception {
    MockHttpServletRequest request = new MockHttpServletRequest();
    if (headerValue != null) {
      request.addHeader(CorrelationIdFilter.HEADER, headerValue);
    }
    MockHttpServletResponse response = new MockHttpServletResponse();
    AtomicBoolean chainCalled = new AtomicBoolean(false);
    FilterChain chain =
        (req, res) -> {
          chainCalled.set(true);
          assertEquals(response.getHeader(CorrelationIdFilter.HEADER), MDC.get("correlationId"));
        };
    filter.doFilter(request, response, chain);
    assertTrue(chainCalled.get());
    assertEquals("no-store", response.getHeader("Cache-Control"));
    assertNull(MDC.get("correlationId"));
    return response;
  }

  @Test
  void keepsValidId() throws Exception {
    MockHttpServletResponse response = run("test-12345678");
    assertEquals("test-12345678", response.getHeader(CorrelationIdFilter.HEADER));
  }

  @Test
  void keepsBoundaryLengths() throws Exception {
    assertEquals("a".repeat(8), run("a".repeat(8)).getHeader(CorrelationIdFilter.HEADER));
    assertEquals("a".repeat(64), run("a".repeat(64)).getHeader(CorrelationIdFilter.HEADER));
  }

  @Test
  void replacesMissingInvalidAndPaddedIds() throws Exception {
    for (String bad :
        new String[] {
          null,
          "",
          "short",
          "a".repeat(65),
          "abcd_efgh",
          "abcd.efgh",
          " test-12345678 ",
          "test 12345678",
          "test/12345678"
        }) {
      String header = run(bad).getHeader(CorrelationIdFilter.HEADER);
      assertTrue(UUID_SHAPE.matcher(header).matches(), "input=" + bad + " header=" + header);
      assertNotEquals(bad, header);
    }
  }
}
