package org.jobsite.identityaccess.api.dto;

/** Body of {@code POST /sessions/mfa-enrollments} (§12). */
public record FirstLoginEnrollmentRequest(String mfaEnrollmentToken) {

  /** Never prints secrets (INV-BC01-14). */
  @Override
  public String toString() {
    return "FirstLoginEnrollmentRequest[***]";
  }
}
