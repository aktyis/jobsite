package org.jobsite.content.api;

import jakarta.servlet.http.HttpServletRequest;
import java.util.Objects;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.infrastructure.web.ProblemFactory;
import org.jobsite.buildingblocks.infrastructure.web.ResultFailureException;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * BC-06's own status mapping (P3-HTTP-STATUS): {@code CONTENT_FEEDBACK_COMMENT_TOO_LONG} is 422;
 * every other failure keeps the status of its error kind.
 */
@RestControllerAdvice(basePackageClasses = ContentApiConfiguration.class)
@Order(Ordered.HIGHEST_PRECEDENCE)
public class ContentProblemAdvice {

  static final String COMMENT_TOO_LONG = "CONTENT_FEEDBACK_COMMENT_TOO_LONG";

  private final ProblemFactory problems;

  public ContentProblemAdvice(ProblemFactory problems) {
    this.problems = Objects.requireNonNull(problems, "problems");
  }

  @ExceptionHandler(ResultFailureException.class)
  public ResponseEntity<Object> failure(ResultFailureException ex, HttpServletRequest request) {
    Error error = ex.error();
    return problems.response(statusOf(error), error.code(), error.message(), request, null);
  }

  /** 422 for a too-long comment (P3-HTTP-STATUS); otherwise the status of the error kind. */
  static HttpStatus statusOf(Error error) {
    return COMMENT_TOO_LONG.equals(error.code())
        ? HttpStatus.UNPROCESSABLE_ENTITY
        : ProblemFactory.statusOf(error.kind());
  }
}
