package org.jobsite.identityaccess.api.dto;

import java.time.Instant;

/** Result of a log-in step (§12): tokens, or the MFA challenge / enrollment token. */
public record LogInResponse(
    String accessToken,
    String idToken,
    Instant expiresAt,
    boolean mfaRequired,
    String mfaChallengeToken,
    boolean mfaEnrollmentRequired,
    String mfaEnrollmentToken) {

  /** Never prints secrets (INV-BC01-14). */
  @Override
  public String toString() {
    return "LogInResponse[***]";
  }
}
