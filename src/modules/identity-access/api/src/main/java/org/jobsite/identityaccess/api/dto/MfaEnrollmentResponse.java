package org.jobsite.identityaccess.api.dto;

/** TOTP enrollment data for the authenticator app (§12). */
public record MfaEnrollmentResponse(String otpauthUri, String secretForManualEntry) {

  /** Never prints secrets (INV-BC01-14). */
  @Override
  public String toString() {
    return "MfaEnrollmentResponse[***]";
  }
}
