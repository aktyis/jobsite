package org.jobsite.partnerintegration.api;

import jakarta.servlet.http.HttpServletRequest;
import java.util.Map;
import java.util.Objects;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.infrastructure.web.ProblemFactory;
import org.jobsite.buildingblocks.infrastructure.web.ResultFailureException;
import org.jobsite.partnerintegration.domain.model.PartnerIntegrationErrors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

/**
 * BC-08 statuses beyond the kernel mapping (package §12, P3-HTTP-STATUS): 413 {@code
 * FILE_TOO_LARGE} with {@code maxBytes} and {@code maxRows}, 422 {@code REQUIRED_FIELDS_UNMAPPED}
 * with {@code missingFields} (thrown by the controller), and a lost optimistic-lock race as 409
 * INVALID_TRANSITION.
 */
@RestControllerAdvice(basePackageClasses = PartnerIntegrationApiConfiguration.class)
@Order(Ordered.HIGHEST_PRECEDENCE)
public class PartnerProblemAdvice {

  private final ProblemFactory problems;
  private final long maxBytes;
  private final int maxRows;

  public PartnerProblemAdvice(
      ProblemFactory problems,
      @Value("${jobsite.partner.import.max-bytes:10485760}") long maxBytes,
      @Value("${jobsite.partner.import.max-rows:5000}") int maxRows) {
    this.problems = Objects.requireNonNull(problems, "problems");
    this.maxBytes = maxBytes;
    this.maxRows = maxRows;
  }

  @ExceptionHandler(ResultFailureException.class)
  public ResponseEntity<Object> failure(ResultFailureException ex, HttpServletRequest request) {
    Error error = ex.error();
    if (PartnerIntegrationErrors.FILE_TOO_LARGE.equals(error.code())) {
      return tooLarge(error, request);
    }
    return problems.response(
        ProblemFactory.statusOf(error.kind()), error.code(), error.message(), request, null);
  }

  @ExceptionHandler(PartnerProblemException.class)
  public ResponseEntity<Object> problem(PartnerProblemException ex, HttpServletRequest request) {
    ResponseEntity<Object> response =
        problems.response(ex.status(), ex.error().code(), ex.error().message(), request, null);
    if (response.getBody() instanceof ProblemDetail body) {
      ex.properties().forEach(body::setProperty);
    }
    return response;
  }

  @ExceptionHandler(MaxUploadSizeExceededException.class)
  public ResponseEntity<Object> multipartTooLarge(HttpServletRequest request) {
    return tooLarge(
        PartnerIntegrationErrors.fileTooLarge("more than " + maxBytes + " bytes"), request);
  }

  @ExceptionHandler(OptimisticLockingFailureException.class)
  public ResponseEntity<Object> lostRace(HttpServletRequest request) {
    Error error =
        PartnerIntegrationErrors.invalidTransition("The partner was changed concurrently.");
    return problems.response(HttpStatus.CONFLICT, error.code(), error.message(), request, null);
  }

  private ResponseEntity<Object> tooLarge(Error error, HttpServletRequest request) {
    ResponseEntity<Object> response =
        problems.response(
            HttpStatus.PAYLOAD_TOO_LARGE, error.code(), error.message(), request, null);
    if (response.getBody() instanceof ProblemDetail body) {
      Map.of("maxBytes", maxBytes, "maxRows", maxRows).forEach(body::setProperty);
    }
    return response;
  }
}
