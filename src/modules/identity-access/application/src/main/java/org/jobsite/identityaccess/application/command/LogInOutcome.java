package org.jobsite.identityaccess.application.command;

import org.jobsite.identityaccess.domain.model.IssuedTokens;

/** The result of a successful password check (package §10 LogIn). */
public sealed interface LogInOutcome {

  /** Tokens issued, no MFA step needed. */
  record Authenticated(IssuedTokens tokens) implements LogInOutcome {}

  /** MFA is enrolled: verify a TOTP code with this challenge token. */
  record MfaRequired(String mfaChallengeToken) implements LogInOutcome {

    @Override
    public String toString() {
      return "MfaRequired[***]";
    }
  }

  /** An administrative account without MFA: enroll first with this token (INV-BC01-09). */
  record MfaEnrollmentRequired(String mfaEnrollmentToken) implements LogInOutcome {

    @Override
    public String toString() {
      return "MfaEnrollmentRequired[***]";
    }
  }
}
