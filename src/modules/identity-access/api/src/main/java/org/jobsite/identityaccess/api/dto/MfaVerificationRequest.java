package org.jobsite.identityaccess.api.dto;

/** Body of {@code POST /sessions/mfa-verifications} (§12). */
public record MfaVerificationRequest(String mfaChallengeToken, String code) {

  /** Never prints secrets (INV-BC01-14). */
  @Override
  public String toString() {
    return "MfaVerificationRequest[***]";
  }
}
