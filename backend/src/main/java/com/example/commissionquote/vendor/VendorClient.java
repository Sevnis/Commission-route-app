package com.example.commissionquote.vendor;

import com.example.commissionquote.domain.CallContext;
import com.example.commissionquote.domain.CommissionVendorPort;
import com.example.commissionquote.domain.QuoteRequest;
import com.example.commissionquote.domain.VendorException;
import com.example.commissionquote.domain.VendorException.FailureType;
import com.example.commissionquote.domain.VendorResult;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.github.resilience4j.core.IntervalFunction;
import io.github.resilience4j.retry.Retry;
import io.github.resilience4j.retry.RetryConfig;
import java.io.IOException;
import java.math.BigDecimal;
import java.net.ConnectException;
import java.net.http.HttpClient;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.ObjectMapper;

/**
 * Vendor client behind {@link CommissionVendorPort}: a {@code RestClient} on the JDK HTTP client
 * forced to HTTP/1.1, with core Resilience4j wired in Java. Retry wraps the circuit breaker, so
 * each attempt is counted and an open breaker ends retries at once (spec doc 05 §2). Every failure
 * is turned into a domain {@link VendorException}; no HTTP or resilience exceptions escape. Headers
 * and bodies are never logged.
 */
@Component
@Slf4j
public class VendorClient implements CommissionVendorPort {
  private static final Set<Integer> RETRYABLE_SERVER_STATUSES = Set.of(500, 502, 503, 504);

  private final VendorProperties properties;
  private final ObjectMapper mapper;
  private final RestClient restClient;
  private final Retry retry;
  private final CircuitBreaker circuitBreaker;

  /**
   * Creates the client from the vendor configuration.
   *
   * @param properties vendor base URL, key, timeouts, retry and breaker settings
   * @param mapper JSON mapper for vendor response bodies
   */
  @SuppressFBWarnings(
      value = "EI_EXPOSE_REP2",
      justification =
          "ObjectMapper is thread-safe once configured and is the shared Spring bean; "
              + "this client never mutates it.")
  public VendorClient(VendorProperties properties, ObjectMapper mapper) {
    this.properties = properties;
    this.mapper = mapper;
    HttpClient httpClient =
        HttpClient.newBuilder()
            .version(HttpClient.Version.HTTP_1_1)
            .connectTimeout(properties.connectTimeout())
            .build();
    JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
    requestFactory.setReadTimeout(properties.readTimeout());
    this.restClient =
        RestClient.builder().requestFactory(requestFactory).baseUrl(properties.baseUrl()).build();
    this.retry = Retry.of("vendor", retryConfig(properties));
    this.circuitBreaker = CircuitBreaker.of("vendor", circuitBreakerConfig(properties));
    this.circuitBreaker
        .getEventPublisher()
        .onStateTransition(
            event ->
                log.warn(
                    "vendor.circuit.state_changed from={} to={}",
                    event.getStateTransition().getFromState(),
                    event.getStateTransition().getToState()));
  }

  @Override
  public VendorResult requestQuote(QuoteRequest request, CallContext context) {
    AtomicInteger attempts = new AtomicInteger();
    Supplier<VendorResult> attempt =
        CircuitBreaker.decorateSupplier(circuitBreaker, () -> callOnce(request, context, attempts));
    try {
      return Retry.decorateSupplier(retry, attempt).get();
    } catch (CallNotPermittedException e) {
      throw new VendorException(
          FailureType.CIRCUIT_OPEN, null, "Vendor circuit breaker is open", e);
    } catch (VendorException e) {
      throw e;
    }
  }

  private static RetryConfig retryConfig(VendorProperties properties) {
    VendorProperties.Retry retry = properties.retry();
    return RetryConfig.custom()
        .maxAttempts(retry.maxAttempts())
        .intervalFunction(
            IntervalFunction.ofExponentialRandomBackoff(
                retry.initialBackoff(),
                retry.multiplier().doubleValue(),
                retry.randomizationFactor().doubleValue()))
        .retryOnException(throwable -> throwable instanceof VendorException ve && isRetryable(ve))
        .failAfterMaxAttempts(true)
        .build();
  }

  private static CircuitBreakerConfig circuitBreakerConfig(VendorProperties properties) {
    VendorProperties.CircuitBreaker breaker = properties.circuitBreaker();
    return CircuitBreakerConfig.custom()
        .slidingWindowType(CircuitBreakerConfig.SlidingWindowType.COUNT_BASED)
        .slidingWindowSize(breaker.windowSize())
        .minimumNumberOfCalls(breaker.minimumCalls())
        .failureRateThreshold(breaker.failureRateThreshold().floatValue())
        .waitDurationInOpenState(breaker.openDuration())
        .permittedNumberOfCallsInHalfOpenState(breaker.halfOpenCalls())
        .automaticTransitionFromOpenToHalfOpenEnabled(true)
        .recordException(
            throwable -> throwable instanceof VendorException ve && isCountedByBreaker(ve))
        .build();
  }

  /**
   * Retry matrix (doc 05 §2): timeouts, connection errors and vendor 500/502/503/504 are retried;
   * unusable responses and other 5xx are not.
   */
  static boolean isRetryable(VendorException failure) {
    return switch (failure.type()) {
      case TIMEOUT, UNREACHABLE -> true;
      case SERVER_ERROR ->
          failure.status() != null && RETRYABLE_SERVER_STATUSES.contains(failure.status());
      default -> false;
    };
  }

  /**
   * Breaker matrix (doc 05 §2): timeouts, connection errors, 5xx and unusable responses count; auth
   * and other 4xx are ignored; a 422 above maximum returns normally and counts as success.
   */
  static boolean isCountedByBreaker(VendorException failure) {
    return switch (failure.type()) {
      case TIMEOUT, UNREACHABLE, SERVER_ERROR, INVALID_RESPONSE -> true;
      default -> false;
    };
  }

  private VendorResult callOnce(QuoteRequest request, CallContext context, AtomicInteger attempts) {
    int attemptNumber = attempts.incrementAndGet();
    long startedNanos = System.nanoTime();
    try {
      VendorRequest body =
          new VendorRequest(
              request.loanAmountCents(), request.loanTermInMonths(), request.riskBand());
      RawResponse raw =
          restClient
              .post()
              .uri("/api/v1/commission-quotes")
              .contentType(MediaType.APPLICATION_JSON)
              .header("api-key", properties.apiKey())
              .header("Idempotency-Key", context.recordId().toString())
              .headers(
                  headers -> {
                    if (context.correlationId() != null) {
                      headers.set("X-Correlation-ID", context.correlationId());
                    }
                  })
              .body(body)
              .exchange((req, res) -> new RawResponse(res.getStatusCode().value(), readBody(res)));
      return handle(raw);
    } catch (VendorException failure) {
      logFailure(attemptNumber, failure, startedNanos);
      throw failure;
    } catch (ResourceAccessException e) {
      VendorException failure = classifyAccessFailure(e);
      logFailure(attemptNumber, failure, startedNanos);
      throw failure;
    } catch (RuntimeException e) {
      VendorException failure = classifyAccessFailure(e);
      logFailure(attemptNumber, failure, startedNanos);
      throw failure;
    }
  }

  private VendorResult handle(RawResponse raw) {
    int status = raw.status();
    if (status == 200) {
      return parseQuote(raw.body());
    }
    if (status == 422) {
      if ("AMOUNT_ABOVE_MAXIMUM".equals(parseProblemCode(raw.body()))) {
        return new VendorResult.AboveMaximum();
      }
      throw new VendorException(FailureType.REJECTED, status, "Vendor rejected the request (422)");
    }
    if (status == 401 || status == 403) {
      throw new VendorException(FailureType.AUTH, status, "Vendor rejected the API key");
    }
    if (status == 504) {
      throw new VendorException(FailureType.TIMEOUT, status, "Vendor timed out");
    }
    if (status >= 400 && status < 500) {
      throw new VendorException(FailureType.REJECTED, status, "Vendor rejected the request");
    }
    if (status >= 500) {
      throw new VendorException(FailureType.SERVER_ERROR, status, "Vendor server error");
    }
    throw new VendorException(FailureType.INVALID_RESPONSE, status, "Unexpected vendor status");
  }

  private VendorResult parseQuote(String body) {
    VendorQuoteResponse quote;
    try {
      quote = mapper.readValue(body, VendorQuoteResponse.class);
    } catch (Exception e) {
      throw new VendorException(
          FailureType.INVALID_RESPONSE, 200, "Vendor response is not a valid quote", e);
    }
    if (quote == null
        || quote.quoteId() == null
        || quote.quoteId().isBlank()
        || quote.commissionRate() == null
        || quote.commissionRate().signum() < 0
        || quote.commissionRate().compareTo(BigDecimal.ONE) > 0
        || quote.totalCommission() == null
        || quote.totalCommission() < 0) {
      throw new VendorException(
          FailureType.INVALID_RESPONSE, 200, "Vendor response has impossible values");
    }
    return new VendorResult.Quoted(
        quote.quoteId(), quote.commissionRate(), quote.totalCommission());
  }

  private String parseProblemCode(String body) {
    try {
      VendorProblem problem = mapper.readValue(body, VendorProblem.class);
      return problem == null ? null : problem.code();
    } catch (Exception e) {
      return null;
    }
  }

  static VendorException classifyAccessFailure(Throwable failure) {
    for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
      if (cause instanceof InterruptedException) {
        Thread.currentThread().interrupt();
        return new VendorException(FailureType.UNREACHABLE, null, "Vendor call interrupted", cause);
      }
      if (cause instanceof HttpTimeoutException) {
        return new VendorException(FailureType.TIMEOUT, null, "Vendor call timed out", cause);
      }
      if (cause instanceof ConnectException) {
        return new VendorException(FailureType.UNREACHABLE, null, "Vendor is unreachable", cause);
      }
    }
    return new VendorException(FailureType.UNREACHABLE, null, "Vendor call failed", failure);
  }

  private void logFailure(int attemptNumber, VendorException failure, long startedNanos) {
    long durationMs = (System.nanoTime() - startedNanos) / 1_000_000L;
    if (failure.type() == FailureType.AUTH) {
      log.error("vendor.auth.failed status={}", failure.status());
    } else {
      log.warn(
          "vendor.attempt.failed attempt={} type={} status={} durationMs={}",
          attemptNumber,
          failure.type(),
          failure.status(),
          durationMs);
    }
  }

  static String readBody(org.springframework.http.client.ClientHttpResponse response) {
    try {
      return new String(response.getBody().readAllBytes(), StandardCharsets.UTF_8);
    } catch (IOException e) {
      throw new VendorException(
          FailureType.INVALID_RESPONSE, null, "Could not read vendor response", e);
    }
  }

  /**
   * Raw vendor HTTP response: status plus body text.
   *
   * @param status HTTP status
   * @param body response body
   */
  private record RawResponse(int status, String body) {}
}
