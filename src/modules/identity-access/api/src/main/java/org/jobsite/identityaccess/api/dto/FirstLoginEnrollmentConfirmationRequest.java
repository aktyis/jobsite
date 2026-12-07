package org.jobsite.identityaccess.api.dto;

/** Body of {@code POST /sessions/mfa-enrollments/confirmations} (§12). */
public record FirstLoginEnrollmentConfirmationRequest(String mfaEnrollmentToken, String code) {

  /** Never prints secrets (INV-BC01-14). */
  @Override
  public String toString() {
    return "FirstLoginEnrollmentConfirmationRequest[***]";
  }
}
