package org.jobsite.identityaccess.domain.model;

/**
 * Purpose of an {@link OtpChallenge} (package §5.2). {@code MFA_LOGIN} holds the short-lived MFA
 * challenge token between a correct password and {@code VerifyMfaCode} (trace risk 8).
 */
public enum OtpPurpose {
  ACCOUNT_ACTIVATION,
  PASSWORD_RESET,
  EMAIL_VERIFICATION,
  MFA_LOGIN
}
