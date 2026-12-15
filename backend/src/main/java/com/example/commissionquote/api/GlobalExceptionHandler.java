package com.example.commissionquote.api;

import com.example.commissionquote.domain.VendorException;
import java.net.URI;
import java.util.List;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;
import org.springframework.web.servlet.resource.NoResourceFoundException;
import tools.jackson.core.JacksonException;
import tools.jackson.core.exc.StreamReadException;

/**
 * Translates every failure into an RFC 9457 ProblemDetail with a stable {@code code}, the {@code
 * correlationId}, and per-field {@code errors} for validation failures. Messages are generic: error
 * responses never contain stack traces, raw input, vendor text, or secrets.
 */
@RestControllerAdvice
@Slf4j
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

  @Override
  protected ResponseEntity<Object> handleMethodArgumentNotValid(
      MethodArgumentNotValidException ex,
      HttpHeaders headers,
      HttpStatusCode status,
      WebRequest request) {
    ProblemDetail problem = problem(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", request);
    problem.setDetail("One or more fields are invalid.");
    List<Map<String, String>> errors =
        ex.getBindingResult().getFieldErrors().stream()
            .map(
                fieldError ->
                    Map.of(
                        "field",
                        fieldError.getField(),
                        "message",
                        fieldError.getDefaultMessage() == null
                            ? "invalid"
                            : fieldError.getDefaultMessage()))
            .toList();
    problem.setProperty("errors", errors);
    return ResponseEntity.status(HttpStatus.BAD_REQUEST)
        .contentType(MediaType.APPLICATION_PROBLEM_JSON)
        .headers(headers)
        .body(problem);
  }

  @Override
  protected ResponseEntity<Object> handleHttpMessageNotReadable(
      HttpMessageNotReadableException ex,
      HttpHeaders headers,
      HttpStatusCode status,
      WebRequest request) {
    Throwable cause = ex.getCause();
    if (cause instanceof StreamReadException) {
      ProblemDetail problem = problem(HttpStatus.BAD_REQUEST, "MALFORMED_REQUEST", request);
      problem.setDetail("The request body is not valid JSON.");
      return ResponseEntity.status(HttpStatus.BAD_REQUEST)
          .contentType(MediaType.APPLICATION_PROBLEM_JSON)
          .headers(headers)
          .body(problem);
    }
    ProblemDetail problem = problem(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", request);
    problem.setDetail("One or more fields are invalid.");
    problem.setProperty(
        "errors", List.of(Map.of("field", extractField(cause), "message", "Invalid value")));
    return ResponseEntity.status(HttpStatus.BAD_REQUEST)
        .contentType(MediaType.APPLICATION_PROBLEM_JSON)
        .headers(headers)
        .body(problem);
  }

  @Override
  protected ResponseEntity<Object> handleHttpMediaTypeNotSupported(
      HttpMediaTypeNotSupportedException ex,
      HttpHeaders headers,
      HttpStatusCode status,
      WebRequest request) {
    return problemResponse(
        HttpStatus.UNSUPPORTED_MEDIA_TYPE, "UNSUPPORTED_MEDIA_TYPE", headers, request);
  }

  @Override
  protected ResponseEntity<Object> handleHttpRequestMethodNotSupported(
      HttpRequestMethodNotSupportedException ex,
      HttpHeaders headers,
      HttpStatusCode status,
      WebRequest request) {
    HttpHeaders responseHeaders = new HttpHeaders();
    responseHeaders.putAll(headers);
    var supportedMethods = ex.getSupportedHttpMethods();
    if (supportedMethods != null) {
      List<String> allowed = supportedMethods.stream().map(HttpMethod::name).toList();
      responseHeaders.set(HttpHeaders.ALLOW, String.join(", ", allowed));
    }
    return problemResponse(
        HttpStatus.METHOD_NOT_ALLOWED, "METHOD_NOT_ALLOWED", responseHeaders, request);
  }

  @Override
  protected ResponseEntity<Object> handleNoResourceFoundException(
      NoResourceFoundException ex, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
    return problemResponse(HttpStatus.NOT_FOUND, "NOT_FOUND", headers, request);
  }

  /**
   * Maps a vendor failure to the API status and stable code from the failure type; the last
   * attempt's failure is the one that reaches this handler.
   *
   * @param ex the vendor failure
   * @param request current request, for the problem instance
   * @return the error response
   */
  @ExceptionHandler(VendorException.class)
  public ResponseEntity<ProblemDetail> onVendorException(VendorException ex, WebRequest request) {
    HttpStatus status;
    String code;
    switch (ex.type()) {
      case TIMEOUT -> {
        status = HttpStatus.GATEWAY_TIMEOUT;
        code = "VENDOR_TIMEOUT";
      }
      case AUTH -> {
        status = HttpStatus.BAD_GATEWAY;
        code = "VENDOR_AUTH_FAILED";
      }
      case REJECTED -> {
        status = HttpStatus.BAD_GATEWAY;
        code = "VENDOR_REJECTED_REQUEST";
      }
      case CIRCUIT_OPEN -> {
        status = HttpStatus.SERVICE_UNAVAILABLE;
        code = "VENDOR_UNAVAILABLE";
      }
      default -> {
        status = HttpStatus.BAD_GATEWAY;
        code = "VENDOR_ERROR";
      }
    }
    ResponseEntity.BodyBuilder response =
        ResponseEntity.status(status).contentType(MediaType.APPLICATION_PROBLEM_JSON);
    if (ex.type() == VendorException.FailureType.CIRCUIT_OPEN) {
      response.header("Retry-After", "30");
    }
    return response.body(problem(status, code, request));
  }

  @Override
  protected ResponseEntity<Object> handleExceptionInternal(
      Exception ex, Object body, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
    return ResponseEntity.status(status)
        .contentType(MediaType.APPLICATION_PROBLEM_JSON)
        .headers(headers)
        .body(problem(status, codeFor(status), request));
  }

  /**
   * Catch-all for unexpected faults (including quote-recording failures): a generic 500
   * ProblemDetail with no internal details.
   *
   * @param ex the unexpected exception
   * @param request current request, for the problem instance
   * @return the error response
   */
  @ExceptionHandler(Exception.class)
  public ResponseEntity<ProblemDetail> onUnexpectedException(Exception ex, WebRequest request) {
    log.error("request.failed", ex);
    return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
        .contentType(MediaType.APPLICATION_PROBLEM_JSON)
        .body(problem(HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_ERROR", request));
  }

  private ResponseEntity<Object> problemResponse(
      HttpStatus status, String code, HttpHeaders headers, WebRequest request) {
    return ResponseEntity.status(status)
        .contentType(MediaType.APPLICATION_PROBLEM_JSON)
        .headers(headers)
        .body(problem(status, code, request));
  }

  private ProblemDetail problem(HttpStatusCode status, String code, WebRequest request) {
    ProblemDetail problem = ProblemDetail.forStatus(status);
    problem.setType(URI.create("https://lending.example.com/problems/" + kebab(code)));
    problem.setTitle(titleFor(code));
    problem.setDetail(detailFor(code));
    problem.setInstance(instanceOf(request));
    problem.setProperty("code", code);
    String correlationId = MDC.get("correlationId");
    if (correlationId != null) {
      problem.setProperty("correlationId", correlationId);
    }
    return problem;
  }

  private String codeFor(HttpStatusCode status) {
    return switch (status.value()) {
      case 400 -> "VALIDATION_FAILED";
      case 404 -> "NOT_FOUND";
      case 405 -> "METHOD_NOT_ALLOWED";
      case 415 -> "UNSUPPORTED_MEDIA_TYPE";
      case 502 -> "VENDOR_ERROR";
      case 503 -> "VENDOR_UNAVAILABLE";
      case 504 -> "VENDOR_TIMEOUT";
      default -> "INTERNAL_ERROR";
    };
  }

  private String titleFor(String code) {
    return switch (code) {
      case "VALIDATION_FAILED" -> "Validation failed";
      case "MALFORMED_REQUEST" -> "Malformed request";
      case "NOT_FOUND" -> "Not found";
      case "METHOD_NOT_ALLOWED" -> "Method not allowed";
      case "UNSUPPORTED_MEDIA_TYPE" -> "Unsupported media type";
      case "VENDOR_ERROR" -> "Vendor error";
      case "VENDOR_AUTH_FAILED" -> "Vendor authentication failed";
      case "VENDOR_REJECTED_REQUEST" -> "Vendor rejected request";
      case "VENDOR_UNAVAILABLE" -> "Vendor unavailable";
      case "VENDOR_TIMEOUT" -> "Vendor timeout";
      default -> "Internal error";
    };
  }

  private String detailFor(String code) {
    return switch (code) {
      case "VALIDATION_FAILED" -> "One or more fields are invalid.";
      case "MALFORMED_REQUEST" -> "The request body is not valid JSON.";
      case "NOT_FOUND" -> "The requested resource was not found.";
      case "METHOD_NOT_ALLOWED" -> "The method is not allowed for this resource.";
      case "UNSUPPORTED_MEDIA_TYPE" -> "Content-Type must be application/json.";
      case "VENDOR_UNAVAILABLE" ->
          "The commission service is temporarily unavailable. Please try again later.";
      case "VENDOR_TIMEOUT" -> "The commission service did not respond in time.";
      case "VENDOR_AUTH_FAILED", "VENDOR_REJECTED_REQUEST", "VENDOR_ERROR" ->
          "The commission service could not complete the request.";
      default -> "An unexpected error occurred.";
    };
  }

  private static String kebab(String code) {
    return code.toLowerCase(java.util.Locale.ROOT).replace('_', '-');
  }

  private static URI instanceOf(WebRequest request) {
    if (request instanceof ServletWebRequest servletWebRequest) {
      return URI.create(servletWebRequest.getRequest().getRequestURI());
    }
    return null;
  }

  private static String extractField(Throwable cause) {
    for (Throwable current = cause; current != null; current = current.getCause()) {
      if (current instanceof JacksonException jacksonException) {
        for (JacksonException.Reference reference : jacksonException.getPath()) {
          if (reference.getPropertyName() != null) {
            return reference.getPropertyName();
          }
        }
      }
    }
    return "body";
  }
}
