package org.jobsite.identityaccess.api;

import jakarta.servlet.http.HttpServletRequest;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.infrastructure.security.ActorAuthentication;
import org.jobsite.buildingblocks.infrastructure.web.CommonCodes;
import org.jobsite.buildingblocks.infrastructure.web.ProblemFactory;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.CurrentUser;
import org.jobsite.identityaccess.domain.model.IdentityAccessErrors;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * Shared HTTP plumbing of the BC-01 controllers: the §12 statuses that differ from the kernel
 * mapping by error kind (410, 422, 423; 400 for a wrong code at an enrollment confirmation), the
 * caller and the session reference.
 */
public final class IdentityAccessHttp {

  private static final Map<String, HttpStatus> OVERRIDES =
      Map.of(
          IdentityAccessErrors.OTP_EXPIRED, HttpStatus.GONE,
          IdentityAccessErrors.ACCOUNT_LOCKED, HttpStatus.LOCKED,
          IdentityAccessErrors.PASSWORD_POLICY_VIOLATION, HttpStatus.UNPROCESSABLE_ENTITY,
          IdentityAccessErrors.ROLE_NOT_ASSIGNABLE, HttpStatus.UNPROCESSABLE_ENTITY);

  private final ProblemFactory problems;
  private final CurrentUser currentUser;

  public IdentityAccessHttp(ProblemFactory problems, CurrentUser currentUser) {
    this.problems = Objects.requireNonNull(problems, "problems");
    this.currentUser = Objects.requireNonNull(currentUser, "currentUser");
  }

  /** The §12 status of a failure. */
  static HttpStatus statusOf(Error error, boolean confirmation) {
    if (confirmation && IdentityAccessErrors.MFA_CODE_INVALID.equals(error.code())) {
      return HttpStatus.BAD_REQUEST;
    }
    HttpStatus override = OVERRIDES.get(error.code());
    return override != null ? override : ProblemFactory.statusOf(error.kind());
  }

  /** The failure as problem+json. */
  ResponseEntity<Object> problem(Error error, HttpServletRequest request, boolean confirmation) {
    return problems.response(
        statusOf(error, confirmation), error.code(), error.message(), request, null);
  }

  /** {@code success} with the mapped body, or the failure as problem+json. */
  <T> ResponseEntity<Object> respond(
      Result<T> result,
      HttpStatus success,
      Function<T, Object> body,
      HttpServletRequest request,
      boolean confirmation) {
    if (result.isFailure()) {
      return problem(result.error(), request, confirmation);
    }
    Object mapped = body == null ? null : body.apply(result.value());
    return mapped == null
        ? ResponseEntity.status(success).build()
        : ResponseEntity.status(success).body(mapped);
  }

  <T> ResponseEntity<Object> respond(
      Result<T> result, HttpStatus success, Function<T, Object> body, HttpServletRequest request) {
    return respond(result, success, body, request, false);
  }

  /** 401 {@code COMMON_UNAUTHENTICATED}. */
  ResponseEntity<Object> unauthenticated(HttpServletRequest request) {
    return problems.response(
        HttpStatus.UNAUTHORIZED,
        CommonCodes.UNAUTHENTICATED,
        "Authentication is required.",
        request,
        new HttpHeaders());
  }

  /** The caller. */
  Actor actor() {
    return currentUser.actor();
  }

  /** The session reference of the authenticated caller, if any. */
  static Optional<String> sessionRef() {
    Authentication auth = SecurityContextHolder.getContext().getAuthentication();
    return auth instanceof ActorAuthentication a ? a.sessionRef() : Optional.empty();
  }

  /** The caller's IP (no proxy headers are trusted here). */
  static String sourceIp(HttpServletRequest request) {
    return request.getRemoteAddr();
  }

  /** The caller's user agent, if any. */
  static String userAgent(HttpServletRequest request) {
    return request.getHeader(HttpHeaders.USER_AGENT);
  }

  static char[] chars(String text) {
    return text == null ? new char[0] : text.toCharArray();
  }
}
