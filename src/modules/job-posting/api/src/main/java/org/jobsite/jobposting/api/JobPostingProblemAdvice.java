package org.jobsite.jobposting.api;

import jakarta.servlet.http.HttpServletRequest;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.ErrorKind;
import org.jobsite.buildingblocks.infrastructure.web.ProblemFactory;
import org.jobsite.buildingblocks.infrastructure.web.ResultFailureException;
import org.jobsite.jobposting.domain.model.JobPostingErrors;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * BC-07 statuses beyond the kernel mapping (package §12): 422 for the business rules on the content
 * (compliance, deadlines, inactive codes), {@code violations[]} for the compliance failure and
 * {@code errors[]} for a validation failure. The field travels in the message: {@code "<field>:
 * reason"}, and the compliance fields after the last {@code ": "}.
 */
@RestControllerAdvice(basePackageClasses = JobPostingApiConfiguration.class)
@Order(Ordered.HIGHEST_PRECEDENCE)
public class JobPostingProblemAdvice {

  private static final Set<String> UNPROCESSABLE =
      Set.of(
          JobPostingErrors.SCHEMA_ORG_NONCOMPLIANT,
          JobPostingErrors.DEADLINE_NOT_IN_FUTURE,
          JobPostingErrors.INACTIVE_TAXONOMY_CODE,
          JobPostingErrors.DEADLINE_NOT_LATER);

  private final ProblemFactory problems;

  public JobPostingProblemAdvice(ProblemFactory problems) {
    this.problems = Objects.requireNonNull(problems, "problems");
  }

  @ExceptionHandler(ResultFailureException.class)
  public ResponseEntity<Object> failure(ResultFailureException ex, HttpServletRequest request) {
    Error error = ex.error();
    HttpStatus status =
        UNPROCESSABLE.contains(error.code())
            ? HttpStatus.UNPROCESSABLE_ENTITY
            : ProblemFactory.statusOf(error.kind());
    ResponseEntity<Object> response =
        problems.response(status, error.code(), error.message(), request, null);
    if (response.getBody() instanceof ProblemDetail body) {
      if (JobPostingErrors.SCHEMA_ORG_NONCOMPLIANT.equals(error.code())) {
        body.setProperty("violations", violations(error.message()));
      } else if (error.kind() == ErrorKind.VALIDATION) {
        body.setProperty("errors", List.of(fieldError(error)));
      }
    }
    return response;
  }

  private static Map<String, String> fieldError(Error error) {
    String message = error.message();
    int cut = message.indexOf(": ");
    Map<String, String> out = new LinkedHashMap<>();
    out.put("field", cut > 0 ? message.substring(0, cut) : null);
    out.put("code", error.code());
    out.put("message", cut > 0 ? message.substring(cut + 2) : message);
    return out;
  }

  private static List<Map<String, String>> violations(String message) {
    int cut = message.lastIndexOf(": ");
    List<Map<String, String>> out = new ArrayList<>();
    if (cut >= 0) {
      for (String field : message.substring(cut + 2).split(",")) {
        if (!field.isBlank()) {
          String[] parts = field.trim().split("=", 2);
          Map<String, String> v = new LinkedHashMap<>();
          v.put("field", parts[0]);
          if (parts.length > 1) {
            v.put("rule", parts[1]);
            v.put("message", parts[0] + " does not satisfy " + parts[1]);
          }
          out.add(v);
        }
      }
    }
    return out;
  }
}
