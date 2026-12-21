package org.jobsite.jobseekerprofile.api;

import jakarta.servlet.http.HttpServletRequest;
import java.util.Objects;
import org.jobsite.buildingblocks.infrastructure.web.ProblemFactory;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** BC-04 problem mapping (Foundations §9.1 P3-HTTP-STATUS), scoped to the BC-04 controllers. */
@RestControllerAdvice(basePackageClasses = JobSeekerProfileApiConfiguration.class)
@Order(Ordered.HIGHEST_PRECEDENCE)
public class JobSeekerProblemAdvice {

  private final ProblemFactory problems;

  public JobSeekerProblemAdvice(ProblemFactory problems) {
    this.problems = Objects.requireNonNull(problems, "problems");
  }

  @ExceptionHandler(JobSeekerProblemException.class)
  public ResponseEntity<Object> problem(JobSeekerProblemException ex, HttpServletRequest request) {
    ResponseEntity<Object> response =
        problems.response(ex.status(), ex.error().code(), ex.error().message(), request, null);
    if (response.getBody() instanceof ProblemDetail body) {
      ex.extensions().forEach(body::setProperty);
    }
    return response;
  }
}
