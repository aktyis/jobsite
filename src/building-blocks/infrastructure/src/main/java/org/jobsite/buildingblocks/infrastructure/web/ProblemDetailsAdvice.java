package org.jobsite.buildingblocks.infrastructure.web;

import jakarta.servlet.http.HttpServletRequest;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.ActorType;
import org.jobsite.buildingblocks.sharedkernel.CurrentUser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.MessageSourceResolvable;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.lang.Nullable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.FieldError;
import org.springframework.validation.ObjectError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/**
 * Maps every {@code Failure} and every exception that leaves a controller to problem+json
 * (Foundations §9.1, §9.2; K-70 … K-73). Exception text never reaches the body; unexpected
 * exceptions are logged with the correlation id and answered with 500 {@code
 * COMMON_INTERNAL_ERROR}.
 */
@RestControllerAdvice
public class ProblemDetailsAdvice extends ResponseEntityExceptionHandler {

  private static final Logger log = LoggerFactory.getLogger(ProblemDetailsAdvice.class);

  private final ProblemFactory problems;
  private final CurrentUser currentUser;

  /** Creates the advice. */
  public ProblemDetailsAdvice(ProblemFactory problems, CurrentUser currentUser) {
    this.problems = Objects.requireNonNull(problems, "problems");
    this.currentUser = Objects.requireNonNull(currentUser, "currentUser");
  }

  /** A {@code Failure} returned through {@code ResultResponses}: status by kind (§9.1). */
  @ExceptionHandler(ResultFailureException.class)
  public ResponseEntity<Object> failure(ResultFailureException ex, HttpServletRequest request) {
    Error error = ex.error();
    return problems.response(
        ProblemFactory.statusOf(error.kind()), error.code(), error.message(), request, null);
  }

  /** Method security denied the call: 401 for guests, 403 otherwise (MFA: §8.4). */
  @ExceptionHandler(AccessDeniedException.class)
  public ResponseEntity<Object> accessDenied(AccessDeniedException ex, HttpServletRequest request) {
    Actor actor = currentUser.actor();
    if (actor.type() != ActorType.USER) {
      return problems.response(
          HttpStatus.UNAUTHORIZED,
          CommonCodes.UNAUTHENTICATED,
          "Authentication is required.",
          request,
          null);
    }
    if (actor.isAdministrative() && !actor.mfaVerified()) {
      return problems.response(
          HttpStatus.FORBIDDEN,
          CommonCodes.MFA_REQUIRED,
          "Multi-factor authentication is required.",
          request,
          null);
    }
    return problems.response(
        HttpStatus.FORBIDDEN, CommonCodes.FORBIDDEN, "Access is denied.", request, null);
  }

  /** Authentication failed inside the MVC layer: 401. */
  @ExceptionHandler(AuthenticationException.class)
  public ResponseEntity<Object> unauthenticated(
      AuthenticationException ex, HttpServletRequest request) {
    return problems.response(
        HttpStatus.UNAUTHORIZED,
        CommonCodes.UNAUTHENTICATED,
        "Authentication is required.",
        request,
        null);
  }

  /** Optimistic lock failure: 409 {@code COMMON_CONCURRENT_MODIFICATION}. */
  @ExceptionHandler(OptimisticLockingFailureException.class)
  public ResponseEntity<Object> concurrentModification(
      OptimisticLockingFailureException ex, HttpServletRequest request) {
    return problems.response(
        HttpStatus.CONFLICT,
        CommonCodes.CONCURRENT_MODIFICATION,
        "The resource was changed by someone else. Reload and try again.",
        request,
        null);
  }

  /** Any other exception is a bug: 500 without details (K-71). */
  @ExceptionHandler(Exception.class)
  public ResponseEntity<Object> unexpected(Exception ex, HttpServletRequest request) {
    log.error(
        "Unexpected exception (correlationId={}) on {} {}",
        problems.correlationId(request),
        request.getMethod(),
        request.getRequestURI(),
        ex);
    return problems.response(
        HttpStatus.INTERNAL_SERVER_ERROR,
        CommonCodes.INTERNAL_ERROR,
        "An unexpected error occurred.",
        request,
        null);
  }

  /** Bean Validation on a request body: 400 {@code COMMON_VALIDATION_FAILED} with errors (K-72). */
  @Override
  protected ResponseEntity<Object> handleMethodArgumentNotValid(
      MethodArgumentNotValidException ex,
      HttpHeaders headers,
      HttpStatusCode status,
      WebRequest request) {
    List<Map<String, String>> errors = new ArrayList<>();
    for (ObjectError e : ex.getBindingResult().getAllErrors()) {
      String field = e instanceof FieldError fe ? fe.getField() : e.getObjectName();
      errors.add(entry(field, e));
    }
    return validationFailed(errors, headers, request);
  }

  /** Bean Validation on method parameters: 400 {@code COMMON_VALIDATION_FAILED} with errors. */
  @Override
  protected ResponseEntity<Object> handleHandlerMethodValidationException(
      HandlerMethodValidationException ex,
      HttpHeaders headers,
      HttpStatusCode status,
      WebRequest request) {
    List<Map<String, String>> errors = new ArrayList<>();
    ex.getParameterValidationResults()
        .forEach(r -> {
          String field = r.getMethodParameter().getParameterName();
          r.getResolvableErrors().forEach(e -> errors.add(entry(field, e)));
        });
    return validationFailed(errors, headers, request);
  }

  /** Every other Spring MVC exception: the status Spring chose, with a kernel code. */
  @Override
  protected ResponseEntity<Object> handleExceptionInternal(
      Exception ex,
      @Nullable Object body,
      HttpHeaders headers,
      HttpStatusCode statusCode,
      WebRequest request) {
    String code = codeOf(statusCode);
    if (statusCode.is5xxServerError()) {
      log.error("Request failed (correlationId={})", problems.correlationId(servlet(request)), ex);
    }
    return problems.response(statusCode, code, defaultMessage(code), servlet(request), headers);
  }

  private ResponseEntity<Object> validationFailed(
      List<Map<String, String>> errors, HttpHeaders headers, WebRequest request) {
    ResponseEntity<Object> response =
        problems.response(
            HttpStatus.BAD_REQUEST,
            CommonCodes.VALIDATION_FAILED,
            "The request is invalid.",
            servlet(request),
            headers);
    if (response.getBody() instanceof ProblemDetail problem) {
      problem.setProperty("errors", errors);
    }
    return response;
  }

  /**
   * One {@code errors[]} entry. Only Bean Validation messages are user text; a binding failure
   * (type mismatch) carries Spring's conversion message with class names, so it gets a fixed text
   * (§9.2, review S4).
   */
  static Map<String, String> entry(String field, MessageSourceResolvable error) {
    Map<String, String> entry = new LinkedHashMap<>();
    entry.put("field", field == null ? "" : field);
    if (error instanceof FieldError fe && fe.isBindingFailure()) {
      entry.put("code", "typeMismatch");
      entry.put("message", "has an invalid value");
      return entry;
    }
    String[] codes = error.getCodes();
    String code = codes != null && codes.length > 0 ? codes[codes.length - 1] : "Invalid";
    entry.put("code", code);
    String message = error.getDefaultMessage();
    entry.put("message", message == null || message.isBlank() ? "is invalid" : message);
    return entry;
  }

  private static String codeOf(HttpStatusCode status) {
    return switch (status.value()) {
      case 401 -> CommonCodes.UNAUTHENTICATED;
      case 403 -> CommonCodes.FORBIDDEN;
      case 404 -> CommonCodes.NOT_FOUND;
      case 405 -> CommonCodes.METHOD_NOT_ALLOWED;
      case 406, 415 -> CommonCodes.UNSUPPORTED_MEDIA_TYPE;
      case 409 -> CommonCodes.CONCURRENT_MODIFICATION;
      case 413 -> CommonCodes.PAYLOAD_TOO_LARGE;
      default ->
          status.is5xxServerError() ? CommonCodes.INTERNAL_ERROR : CommonCodes.MALFORMED_REQUEST;
    };
  }

  private static String defaultMessage(String code) {
    return switch (code) {
      case CommonCodes.UNAUTHENTICATED -> "Authentication is required.";
      case CommonCodes.FORBIDDEN -> "Access is denied.";
      case CommonCodes.NOT_FOUND -> "The resource was not found.";
      case CommonCodes.METHOD_NOT_ALLOWED -> "The HTTP method is not allowed for this resource.";
      case CommonCodes.UNSUPPORTED_MEDIA_TYPE -> "The media type is not supported.";
      case CommonCodes.CONCURRENT_MODIFICATION -> "The resource was changed by someone else.";
      case CommonCodes.PAYLOAD_TOO_LARGE -> "The request is too large.";
      case CommonCodes.INTERNAL_ERROR -> "An unexpected error occurred.";
      default -> "The request could not be read.";
    };
  }

  private static HttpServletRequest servlet(WebRequest request) {
    return request instanceof ServletWebRequest swr ? swr.getRequest() : null;
  }
}
