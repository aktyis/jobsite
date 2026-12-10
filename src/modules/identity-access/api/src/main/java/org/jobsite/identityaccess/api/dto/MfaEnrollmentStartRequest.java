package org.jobsite.identityaccess.api.dto;

/**
 * Body of {@code POST /users/me/mfa-enrollments} (§12, G-W1-BC01-REENROLL): the current TOTP code,
 * required when MFA is already enabled; the body may be omitted for a first enrollment.
 */
public record MfaEnrollmentStartRequest(String currentCode) {

  /** Never prints secrets (INV-BC01-14). */
  @Override
  public String toString() {
    return "MfaEnrollmentStartRequest[***]";
  }
}
