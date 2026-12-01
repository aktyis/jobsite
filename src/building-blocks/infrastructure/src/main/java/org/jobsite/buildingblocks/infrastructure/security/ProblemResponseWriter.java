package org.jobsite.buildingblocks.infrastructure.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Objects;
import org.jobsite.buildingblocks.infrastructure.web.ProblemFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;

/** Writes problem+json from security filters, outside Spring MVC (Foundations §9.2). */
final class ProblemResponseWriter {

  private final ProblemFactory problems;
  private final ObjectMapper json;

  ProblemResponseWriter(ProblemFactory problems, ObjectMapper json) {
    this.problems = Objects.requireNonNull(problems, "problems");
    this.json = Objects.requireNonNull(json, "json");
  }

  void write(
      HttpServletRequest request,
      HttpServletResponse response,
      HttpStatus status,
      String code,
      String message)
      throws IOException {
    if (response.isCommitted()) {
      return;
    }
    ProblemDetail problem = problems.problem(status, code, message, request);
    response.setStatus(status.value());
    response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
    response.setCharacterEncoding("UTF-8");
    json.writeValue(response.getOutputStream(), problem);
  }
}
