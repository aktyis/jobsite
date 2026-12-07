package org.jobsite.identityaccess.api.dto;

/** Body of {@code POST /users/me/mfa-enrollments/confirmations} (§12). */
public record MfaConfirmationRequest(String code) {

  /** Never prints secrets (INV-BC01-14). */
  @Override
  public String toString() {
    return "MfaConfirmationRequest[***]";
  }
}
