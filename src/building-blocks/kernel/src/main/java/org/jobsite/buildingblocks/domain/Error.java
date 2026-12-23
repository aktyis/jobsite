package org.jobsite.buildingblocks.domain;

import java.util.regex.Pattern;

/**
 * An expected failure (Foundations §3.3, §5.3): code, user-safe message and kind.
 *
 * <p>K-20: the code matches {@code ^[A-Z][A-Z0-9]*(_[A-Z0-9]+)+$} ({@code <MODULE>_<REASON>}), the
 * message is not blank and the kind is not {@code null}; otherwise {@link
 * IllegalArgumentException}. The prefix {@code COMMON_} is reserved for kernel and HTTP-layer
 * codes.
 *
 * <p>Note: shadows {@code java.lang.Error}; import {@code org.jobsite.buildingblocks.domain.Error}
 * explicitly.
 *
 * @param code error code, e.g. {@code JOB_POSTING_INVALID_TRANSITION}
 * @param message human-readable fallback message (the HTTP layer localizes by code, §9.2)
 * @param kind failure category
 */
@SuppressWarnings("JavaLangClash") // the name is fixed by Foundations §5.3
public record Error(String code, String message, ErrorKind kind) {

  private static final Pattern CODE = Pattern.compile("^[A-Z][A-Z0-9]*(_[A-Z0-9]+)+$");

  /** Validates the three fields (K-20). */
  public Error {
    if (code == null || !CODE.matcher(code).matches()) {
      throw new IllegalArgumentException(
          "error code must match " + CODE.pattern() + ", was " + code);
    }
    if (message == null || message.isBlank()) {
      throw new IllegalArgumentException("error message must not be blank (code " + code + ")");
    }
    if (kind == null) {
      throw new IllegalArgumentException("error kind must not be null (code " + code + ")");
    }
  }

  /** A {@link ErrorKind#VALIDATION} error (HTTP 400). */
  public static Error validation(String code, String message) {
    return new Error(code, message, ErrorKind.VALIDATION);
  }

  /** A {@link ErrorKind#NOT_FOUND} error (HTTP 404). */
  public static Error notFound(String code, String message) {
    return new Error(code, message, ErrorKind.NOT_FOUND);
  }

  /** A {@link ErrorKind#FORBIDDEN} error (HTTP 403). */
  public static Error forbidden(String code, String message) {
    return new Error(code, message, ErrorKind.FORBIDDEN);
  }

  /** An {@link ErrorKind#UNAUTHENTICATED} error (HTTP 401). */
  public static Error unauthenticated(String code, String message) {
    return new Error(code, message, ErrorKind.UNAUTHENTICATED);
  }

  /** A {@link ErrorKind#CONFLICT} error (HTTP 409). */
  public static Error conflict(String code, String message) {
    return new Error(code, message, ErrorKind.CONFLICT);
  }

  /** An {@link ErrorKind#INVALID_STATE} error (HTTP 409). */
  public static Error invalidState(String code, String message) {
    return new Error(code, message, ErrorKind.INVALID_STATE);
  }

  /** A {@link ErrorKind#RATE_LIMITED} error (HTTP 429). */
  public static Error rateLimited(String code, String message) {
    return new Error(code, message, ErrorKind.RATE_LIMITED);
  }

  /** An {@link ErrorKind#UNAVAILABLE} error (HTTP 503; retried by the inbox). */
  public static Error unavailable(String code, String message) {
    return new Error(code, message, ErrorKind.UNAVAILABLE);
  }
}
