package com.example.commissionquote.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.example.commissionquote.domain.VendorException;
import com.example.commissionquote.domain.VendorException.FailureType;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.core.MethodParameter;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.mock.http.MockHttpInputMessage;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.servlet.resource.NoResourceFoundException;

class GlobalExceptionHandlerTest {
  private final GlobalExceptionHandler handler = new GlobalExceptionHandler();
  private ServletWebRequest webRequest;

  @BeforeEach
  void setUp() {
    MDC.put("correlationId", "corr-12345678");
    MockHttpServletRequest request =
        MockMvcRequestBuilders.post("/api/v1/quotes").buildRequest(null);
    webRequest = new ServletWebRequest(request);
  }

  @AfterEach
  void tearDown() {
    MDC.remove("correlationId");
  }

  private static ProblemDetail bodyOf(ResponseEntity<?> response) {
    ProblemDetail problem = (ProblemDetail) response.getBody();
    return java.util.Objects.requireNonNull(problem);
  }

  private static Object propertyOf(ResponseEntity<?> response, String name) {
    ProblemDetail problem = (ProblemDetail) response.getBody();
    if (problem == null) {
      throw new AssertionError("missing problem body");
    }
    var properties = problem.getProperties();
    if (properties == null) {
      throw new AssertionError("missing problem properties");
    }
    return properties.get(name);
  }

  private void assertProblem(ResponseEntity<?> response, int status, String code, String title) {
    assertEquals(status, response.getStatusCode().value());
    assertEquals(MediaType.APPLICATION_PROBLEM_JSON, response.getHeaders().getContentType());
    ProblemDetail problem = bodyOf(response);
    assertEquals(code, problem.getProperties().get("code"));
    assertEquals("corr-12345678", problem.getProperties().get("correlationId"));
    assertEquals(title, problem.getTitle());
    assertEquals(status, problem.getStatus());
    assertEquals(
        "https://lending.example.com/problems/" + code.toLowerCase().replace('_', '-'),
        problem.getType().toString());
    assertEquals("/api/v1/quotes", problem.getInstance().toString());
  }

  @Test
  void vendorTimeoutMapsTo504() {
    ResponseEntity<ProblemDetail> response =
        handler.onVendorException(new VendorException(FailureType.TIMEOUT, null, "t"), webRequest);
    assertProblem(response, 504, "VENDOR_TIMEOUT", "Vendor timeout");
    assertNull(response.getHeaders().getFirst("Retry-After"));
  }

  @Test
  void vendorAuthMapsTo502() {
    ResponseEntity<ProblemDetail> response =
        handler.onVendorException(new VendorException(FailureType.AUTH, 401, "a"), webRequest);
    assertProblem(response, 502, "VENDOR_AUTH_FAILED", "Vendor authentication failed");
  }

  @Test
  void vendorRejectedMapsTo502() {
    ResponseEntity<ProblemDetail> response =
        handler.onVendorException(new VendorException(FailureType.REJECTED, 400, "r"), webRequest);
    assertProblem(response, 502, "VENDOR_REJECTED_REQUEST", "Vendor rejected request");
  }

  @Test
  void vendorServerErrorMapsTo502() {
    ResponseEntity<ProblemDetail> response =
        handler.onVendorException(
            new VendorException(FailureType.SERVER_ERROR, 503, "s"), webRequest);
    assertProblem(response, 502, "VENDOR_ERROR", "Vendor error");
  }

  @Test
  void vendorUnreachableAndInvalidMapTo502() {
    assertProblem(
        handler.onVendorException(
            new VendorException(FailureType.UNREACHABLE, null, "u"), webRequest),
        502,
        "VENDOR_ERROR",
        "Vendor error");
    assertProblem(
        handler.onVendorException(
            new VendorException(FailureType.INVALID_RESPONSE, 200, "i"), webRequest),
        502,
        "VENDOR_ERROR",
        "Vendor error");
  }

  @Test
  void circuitOpenMapsTo503WithRetryAfter() {
    ResponseEntity<ProblemDetail> response =
        handler.onVendorException(
            new VendorException(FailureType.CIRCUIT_OPEN, null, "c"), webRequest);
    assertProblem(response, 503, "VENDOR_UNAVAILABLE", "Vendor unavailable");
    assertEquals("30", response.getHeaders().getFirst("Retry-After"));
  }

  @Test
  void validationErrorsCarryFieldMessages() throws Exception {
    MethodParameter parameter =
        new MethodParameter(QuoteController.class.getMethod("quote", QuoteRequest.class), 0);
    BeanPropertyBindingResult bindingResult = new BeanPropertyBindingResult(new Object(), "req");
    bindingResult.addError(
        new FieldError(
            "req", "loanTermInMonths", null, false, null, null, "must be between 12 and 480"));
    bindingResult.addError(new FieldError("req", "loanAmount", null, false, null, null, null));
    MethodArgumentNotValidException ex =
        new MethodArgumentNotValidException(parameter, bindingResult);
    ResponseEntity<Object> response =
        handler.handleMethodArgumentNotValid(
            ex, new HttpHeaders(), HttpStatus.BAD_REQUEST, webRequest);
    assertProblem(response, 400, "VALIDATION_FAILED", "Validation failed");
    assertEquals(
        List.of(
            java.util.Map.of("field", "loanTermInMonths", "message", "must be between 12 and 480"),
            java.util.Map.of("field", "loanAmount", "message", "invalid")),
        propertyOf(response, "errors"));
  }

  @Test
  void unreadableWithoutJacksonCauseIsValidationWithBodyField() {
    HttpMessageNotReadableException ex =
        new HttpMessageNotReadableException(
            "bad", new IllegalStateException("x"), new MockHttpInputMessage(new byte[0]));
    ResponseEntity<Object> response =
        handler.handleHttpMessageNotReadable(
            ex, new HttpHeaders(), HttpStatus.BAD_REQUEST, webRequest);
    assertProblem(response, 400, "VALIDATION_FAILED", "Validation failed");
    Object errors = propertyOf(response, "errors");
    assertTrue(errors.toString().contains("body"), errors.toString());
  }

  @Test
  void notFoundMapping() {
    ResponseEntity<Object> response =
        handler.handleNoResourceFoundException(
            new NoResourceFoundException(org.springframework.http.HttpMethod.GET, "/nope", "/nope"),
            new HttpHeaders(),
            HttpStatus.NOT_FOUND,
            webRequest);
    assertProblem(response, 404, "NOT_FOUND", "Not found");
  }

  @Test
  void unsupportedMediaTypeMapping() {
    ResponseEntity<Object> response =
        handler.handleHttpMediaTypeNotSupported(
            new HttpMediaTypeNotSupportedException("text/plain"),
            new HttpHeaders(),
            HttpStatus.UNSUPPORTED_MEDIA_TYPE,
            webRequest);
    assertProblem(response, 415, "UNSUPPORTED_MEDIA_TYPE", "Unsupported media type");
  }

  @Test
  void methodNotAllowedMappingIncludesAllowHeader() {
    ResponseEntity<Object> response =
        handler.handleHttpRequestMethodNotSupported(
            new HttpRequestMethodNotSupportedException("GET"),
            new HttpHeaders(),
            HttpStatus.METHOD_NOT_ALLOWED,
            webRequest);
    assertProblem(response, 405, "METHOD_NOT_ALLOWED", "Method not allowed");
  }

  @Test
  void genericFailuresBecomeSafeInternalError() {
    ResponseEntity<Object> response =
        handler.handleExceptionInternal(
            new IllegalStateException("secret-db-detail"),
            null,
            new HttpHeaders(),
            HttpStatus.INTERNAL_SERVER_ERROR,
            webRequest);
    assertProblem(response, 500, "INTERNAL_ERROR", "Internal error");
    assertEquals("An unexpected error occurred.", bodyOf(response).getDetail());
    assertTrue(!bodyOf(response).getDetail().contains("secret"), bodyOf(response).getDetail());
  }

  @Test
  void internalHandlerMapsStatusesToCodes() {
    var cases =
        java.util.Map.of(
            400, "VALIDATION_FAILED",
            404, "NOT_FOUND",
            405, "METHOD_NOT_ALLOWED",
            415, "UNSUPPORTED_MEDIA_TYPE",
            502, "VENDOR_ERROR",
            503, "VENDOR_UNAVAILABLE",
            504, "VENDOR_TIMEOUT");
    for (var entry : cases.entrySet()) {
      ResponseEntity<Object> response =
          handler.handleExceptionInternal(
              new IllegalStateException("x"),
              null,
              new HttpHeaders(),
              HttpStatus.valueOf(entry.getKey()),
              webRequest);
      assertEquals(entry.getValue(), propertyOf(response, "code"));
    }
  }

  @Test
  void problemWithoutCorrelationContextOmitsCorrelationAndInstance() {
    MDC.remove("correlationId");
    ResponseEntity<ProblemDetail> response =
        handler.onVendorException(new VendorException(FailureType.AUTH, 401, "a"), null);
    ProblemDetail problem = bodyOf(response);
    assertNull(problem.getInstance());
    assertTrue(!problem.getProperties().containsKey("correlationId"));
  }

  @Test
  void unreadableWithIndexOnlyJacksonPathFallsBackToBodyField() {
    tools.jackson.core.JacksonException cause =
        tools.jackson.core.JacksonException.wrapWithPath(
            new IllegalStateException("x"),
            new tools.jackson.core.JacksonException.Reference(null, 0));
    HttpMessageNotReadableException ex =
        new HttpMessageNotReadableException("bad", cause, new MockHttpInputMessage(new byte[0]));
    ResponseEntity<Object> response =
        handler.handleHttpMessageNotReadable(
            ex, new HttpHeaders(), HttpStatus.BAD_REQUEST, webRequest);
    assertProblem(response, 400, "VALIDATION_FAILED", "Validation failed");
    Object errors = propertyOf(response, "errors");
    assertTrue(errors.toString().contains("body"), errors.toString());
  }
}
