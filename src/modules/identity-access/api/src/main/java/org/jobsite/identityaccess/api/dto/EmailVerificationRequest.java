package org.jobsite.identityaccess.api.dto;

/** Body of {@code POST /email-verifications} (§12). */
public record EmailVerificationRequest(String token) {

  /** Never prints secrets (INV-BC01-14). */
  @Override
  public String toString() {
    return "EmailVerificationRequest[***]";
  }
}
