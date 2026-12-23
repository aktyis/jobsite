package org.jobsite.backoffice.api;

import jakarta.servlet.http.HttpServletRequest;
import java.util.Objects;
import org.jobsite.buildingblocks.infrastructure.web.ProblemFactory;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Statuses beyond the kernel mapping (package 12): the owner's rejection of a routed command with
 * {@code auditEntryId} and {@code steps}, and 405 / 406.
 */
@RestControllerAdvice(basePackageClasses = BackOfficeApiConfiguration.class)
@Order(Ordered.HIGHEST_PRECEDENCE)
public class BackOfficeProblemAdvice {

  private final ProblemFactory problems;

  public BackOfficeProblemAdvice(ProblemFactory problems) {
    this.problems = Objects.requireNonNull(problems, "problems");
  }

  @ExceptionHandler(OwnerRejectionException.class)
  public ResponseEntity<Object> ownerRejection(
      OwnerRejectionException ex, HttpServletRequest request) {
    var first = ex.first();
    ResponseEntity<Object> response =
        problems.response(
            ProblemFactory.statusOf(first.ownerErrorKind()),
            first.ownerErrorCode(),
            "The owner module rejected the action.",
            request,
            null);
    if (response.getBody() instanceof ProblemDetail body) {
      body.setProperty("auditEntryId", first.auditEntryId().value().toString());
      body.setProperty("steps", Dtos.steps(ex.result()));
    }
    return response;
  }

  @ExceptionHandler(BackOfficeProblemException.class)
  public ResponseEntity<Object> problem(BackOfficeProblemException ex, HttpServletRequest request) {
    return problems.response(ex.status(), ex.error().code(), ex.error().message(), request, null);
  }
}
