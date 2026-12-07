package org.jobsite.taxonomy.api;

import jakarta.servlet.http.HttpServletRequest;
import java.util.Objects;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.infrastructure.web.ProblemFactory;
import org.jobsite.taxonomy.domain.model.TaxonomyErrors;
import org.jobsite.taxonomy.domain.model.TaxonomyWriteConflictException;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * BC-02's own status mapping (Foundations §9.1 P3-HTTP-STATUS), scoped to its controllers:
 * problem+json with {@code code} and {@code correlationId}, plus {@code rowErrors} for a rejected
 * import.
 */
@RestControllerAdvice(basePackageClasses = TaxonomyApiConfiguration.class)
@Order(Ordered.HIGHEST_PRECEDENCE)
public class TaxonomyProblemAdvice {

  private final ProblemFactory problems;

  public TaxonomyProblemAdvice(ProblemFactory problems) {
    this.problems = Objects.requireNonNull(problems, "problems");
  }

  @ExceptionHandler(TaxonomyProblemException.class)
  public ResponseEntity<Object> problem(TaxonomyProblemException ex, HttpServletRequest request) {
    ResponseEntity<Object> response =
        problems.response(ex.status(), ex.error().code(), ex.error().message(), request, null);
    if (ex.rowErrors() != null && response.getBody() instanceof ProblemDetail body) {
      body.setProperty("rowErrors", ex.rowErrors());
    }
    return response;
  }

  /**
   * A lost race that surfaces outside a handler's own mapping (commit-time optimistic-lock check, a
   * constraint at flush): 409 with a module code, not 500 (code review S2). On publish it is {@code
   * TAXONOMY_CONCURRENT_PUBLISH} (Q-BC02-P07); elsewhere {@code TAXONOMY_CHANGE_CONFLICT}.
   */
  @ExceptionHandler({
    TaxonomyWriteConflictException.class,
    OptimisticLockingFailureException.class,
    DataIntegrityViolationException.class
  })
  public ResponseEntity<Object> concurrentWrite(RuntimeException ex, HttpServletRequest request) {
    Error error =
        isPublish(request) ? TaxonomyErrors.concurrentPublish() : TaxonomyErrors.concurrentChange();
    return problems.response(HttpStatus.CONFLICT, error.code(), error.message(), request, null);
  }

  private static boolean isPublish(HttpServletRequest request) {
    String uri = request.getRequestURI();
    return "POST".equals(request.getMethod()) && uri != null && uri.endsWith("/taxonomy-releases");
  }
}
