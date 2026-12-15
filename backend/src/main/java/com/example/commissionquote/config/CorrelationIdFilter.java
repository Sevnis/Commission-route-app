package com.example.commissionquote.config;

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.UUID;
import java.util.regex.Pattern;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Assigns or validates the {@code X-Correlation-ID} for every request and propagates it via MDC. A
 * request ID is kept only when it exactly matches {@code ^[A-Za-z0-9-]{8,64}$} (no trimming);
 * anything else is replaced with a generated UUID. Every response also carries {@code
 * Cache-Control: no-store}.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class CorrelationIdFilter extends OncePerRequestFilter {
  /** Correlation ID response/request header name. */
  public static final String HEADER = "X-Correlation-ID";

  private static final Pattern VALID_ID = Pattern.compile("^[A-Za-z0-9-]{8,64}$");

  @Override
  @SuppressFBWarnings(
      value = "HRS_REQUEST_PARAMETER_TO_HTTP_HEADER",
      justification =
          "Echoed only after exactly matching ^[A-Za-z0-9-]{8,64}$; anything else is replaced "
              + "with a generated UUID, so no CRLF can reach the header.")
  protected void doFilterInternal(
      HttpServletRequest req, HttpServletResponse resp, FilterChain chain)
      throws ServletException, IOException {
    String incoming = req.getHeader(HEADER);
    String correlationId =
        (incoming != null && VALID_ID.matcher(incoming).matches())
            ? incoming
            : UUID.randomUUID().toString();
    MDC.put("correlationId", correlationId);
    resp.setHeader(HEADER, correlationId);
    resp.setHeader("Cache-Control", "no-store");
    try {
      chain.doFilter(req, resp);
    } finally {
      MDC.remove("correlationId");
    }
  }
}
