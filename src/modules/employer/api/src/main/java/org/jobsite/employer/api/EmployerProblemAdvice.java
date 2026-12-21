package org.jobsite.employer.api;

import jakarta.servlet.http.HttpServletRequest;
import java.util.Objects;
import java.util.Set;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.infrastructure.web.ProblemFactory;
import org.jobsite.buildingblocks.infrastructure.web.ResultFailureException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * BC-05 statuses beyond the kernel mapping (package §12): 422 {@code _MEMBER_NOT_ELIGIBLE}; 409 for
 * the four {@code _TAKEN} codes with {@code contactUrl} and {@code recoveryUrl} (Q-BC05-P20);
 * 415/413 upload failures with the BC-03 rules.
 */
@RestControllerAdvice(basePackageClasses = EmployerApiConfiguration.class)
@Order(Ordered.HIGHEST_PRECEDENCE)
public class EmployerProblemAdvice {

  private static final Set<String> TAKEN =
      Set.of(
          "EMPLOYER_COMPANY_ID_TAKEN",
          "EMPLOYER_REGISTRATION_NUMBER_TAKEN",
          "EMPLOYER_EMAIL_TAKEN",
          "EMPLOYER_MOBILE_TAKEN");

  private final ProblemFactory problems;
  private final String contactUrl;
  private final String recoveryUrl;

  public EmployerProblemAdvice(
      ProblemFactory problems,
      @Value("${jobsite.employer.contact-url:/contact}") String contactUrl,
      @Value("${jobsite.employer.recovery-url:/account/recovery}") String recoveryUrl) {
    this.problems = Objects.requireNonNull(problems, "problems");
    this.contactUrl = contactUrl;
    this.recoveryUrl = recoveryUrl;
  }

  @ExceptionHandler(ResultFailureException.class)
  public ResponseEntity<Object> failure(ResultFailureException ex, HttpServletRequest request) {
    Error error = ex.error();
    if ("EMPLOYER_MEMBER_NOT_ELIGIBLE".equals(error.code())) {
      return problems.response(
          HttpStatus.UNPROCESSABLE_ENTITY, error.code(), error.message(), request, null);
    }
    ResponseEntity<Object> response =
        problems.response(
            TAKEN.contains(error.code())
                ? HttpStatus.CONFLICT
                : ProblemFactory.statusOf(error.kind()),
            error.code(),
            error.message(),
            request,
            null);
    if (TAKEN.contains(error.code()) && response.getBody() instanceof ProblemDetail body) {
      body.setProperty("contactUrl", contactUrl);
      body.setProperty("recoveryUrl", recoveryUrl);
    }
    return response;
  }

  @ExceptionHandler(EmployerProblemException.class)
  public ResponseEntity<Object> problem(EmployerProblemException ex, HttpServletRequest request) {
    ResponseEntity<Object> response =
        problems.response(ex.status(), ex.error().code(), ex.error().message(), request, null);
    if (response.getBody() instanceof ProblemDetail body) {
      ex.properties().forEach(body::setProperty);
    }
    return response;
  }
}
