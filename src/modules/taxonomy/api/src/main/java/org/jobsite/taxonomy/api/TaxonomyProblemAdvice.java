package org.jobsite.taxonomy.api;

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
}
