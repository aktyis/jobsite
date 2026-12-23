package org.jobsite.identityaccess.domain.model;

import org.jobsite.buildingblocks.domain.Error;

/**
 * The {@code IDENTITY_ACCESS_*} error catalogue (package §9.3, §10, §12). Messages are user-safe
 * and never carry a secret or a login name (INV-BC01-08, INV-BC01-14).
 */
public final class IdentityAccessErrors {

  public static final String EMAIL_TAKEN = "IDENTITY_ACCESS_EMAIL_TAKEN";
  public static final String MOBILE_TAKEN = "IDENTITY_ACCESS_MOBILE_TAKEN";
  public static final String INVALID_EMAIL = "IDENTITY_ACCESS_INVALID_EMAIL";
  public static final String INVALID_MOBILE = "IDENTITY_ACCESS_INVALID_MOBILE";
  public static final String PASSWORD_POLICY_VIOLATION =
      "IDENTITY_ACCESS_PASSWORD_POLICY_VIOLATION";
  public static final String ROLE_NOT_ASSIGNABLE = "IDENTITY_ACCESS_ROLE_NOT_ASSIGNABLE";
  public static final String PROVIDER_UNAVAILABLE = "IDENTITY_ACCESS_PROVIDER_UNAVAILABLE";
  public static final String INVALID_TRANSITION = "IDENTITY_ACCESS_INVALID_TRANSITION";
  public static final String ACCOUNT_NOT_FOUND = "IDENTITY_ACCESS_ACCOUNT_NOT_FOUND";
  public static final String OTP_INVALID = "IDENTITY_ACCESS_OTP_INVALID";
  public static final String OTP_EXPIRED = "IDENTITY_ACCESS_OTP_EXPIRED";
  public static final String OTP_ATTEMPTS_EXCEEDED = "IDENTITY_ACCESS_OTP_ATTEMPTS_EXCEEDED";
  public static final String OTP_RESEND_RATE_LIMITED = "IDENTITY_ACCESS_OTP_RESEND_RATE_LIMITED";
  public static final String EMAIL_TOKEN_INVALID = "IDENTITY_ACCESS_EMAIL_TOKEN_INVALID";
  public static final String INVALID_CREDENTIALS = "IDENTITY_ACCESS_INVALID_CREDENTIALS";
  public static final String ACCOUNT_NOT_ACTIVATED = "IDENTITY_ACCESS_ACCOUNT_NOT_ACTIVATED";
  public static final String ACCOUNT_LOCKED = "IDENTITY_ACCESS_ACCOUNT_LOCKED";
  public static final String ACCOUNT_DISABLED = "IDENTITY_ACCESS_ACCOUNT_DISABLED";
  public static final String MFA_CODE_INVALID = "IDENTITY_ACCESS_MFA_CODE_INVALID";
  public static final String MFA_ENROLLMENT_TOKEN_INVALID =
      "IDENTITY_ACCESS_MFA_ENROLLMENT_TOKEN_INVALID";
  public static final String RESET_CODE_INVALID = "IDENTITY_ACCESS_RESET_CODE_INVALID";
  public static final String SESSION_EXPIRED = "IDENTITY_ACCESS_SESSION_EXPIRED";
  public static final String INVALID_QUERY = "IDENTITY_ACCESS_INVALID_QUERY";
  public static final String SETTING_INVALID = "IDENTITY_ACCESS_SETTING_INVALID";

  private IdentityAccessErrors() {}

  public static Error emailTaken() {
    return Error.conflict(EMAIL_TAKEN, "The email address is already in use.");
  }

  public static Error mobileTaken() {
    return Error.conflict(MOBILE_TAKEN, "The mobile number is already in use.");
  }

  public static Error invalidEmail() {
    return Error.validation(INVALID_EMAIL, "The email address is not valid.");
  }

  public static Error invalidMobile() {
    return Error.validation(INVALID_MOBILE, "The mobile number is not valid.");
  }

  /** The violation listing every failed rule by name (AC-BC01-03). */
  public static Error passwordPolicyViolation(java.util.List<PasswordRule> failedRules) {
    StringBuilder rules = new StringBuilder();
    for (PasswordRule rule : failedRules) {
      if (!rules.isEmpty()) {
        rules.append(", ");
      }
      rules.append(rule.name());
    }
    return Error.validation(
        PASSWORD_POLICY_VIOLATION, "The password violates the policy: " + rules + ".");
  }

  public static Error roleNotAssignable() {
    return Error.validation(ROLE_NOT_ASSIGNABLE, "The role cannot be assigned to this account.");
  }

  public static Error providerUnavailable() {
    return Error.unavailable(PROVIDER_UNAVAILABLE, "The identity provider is unavailable.");
  }

  public static Error invalidTransition() {
    return Error.invalidState(
        INVALID_TRANSITION, "The operation is not allowed in the account's current state.");
  }

  public static Error accountNotFound() {
    return Error.notFound(ACCOUNT_NOT_FOUND, "The account does not exist.");
  }

  public static Error otpInvalid() {
    return Error.validation(OTP_INVALID, "The code is not valid.");
  }

  public static Error otpExpired() {
    return Error.validation(OTP_EXPIRED, "The code has expired.");
  }

  public static Error otpAttemptsExceeded() {
    return Error.rateLimited(
        OTP_ATTEMPTS_EXCEEDED, "Too many wrong codes. Please request a new code.");
  }

  public static Error otpResendRateLimited() {
    return Error.rateLimited(
        OTP_RESEND_RATE_LIMITED, "Too many code requests. Please try again later.");
  }

  public static Error emailTokenInvalid() {
    return Error.validation(EMAIL_TOKEN_INVALID, "The verification link is not valid.");
  }

  public static Error invalidCredentials() {
    return Error.unauthenticated(INVALID_CREDENTIALS, "The login name or password is wrong.");
  }

  public static Error accountNotActivated() {
    return Error.forbidden(ACCOUNT_NOT_ACTIVATED, "The account is not activated yet.");
  }

  public static Error accountLocked() {
    return Error.forbidden(ACCOUNT_LOCKED, "The account is temporarily locked.");
  }

  public static Error accountDisabled() {
    return Error.forbidden(ACCOUNT_DISABLED, "The account is disabled.");
  }

  public static Error mfaCodeInvalid() {
    return Error.unauthenticated(MFA_CODE_INVALID, "The authentication code is not valid.");
  }

  public static Error mfaEnrollmentTokenInvalid() {
    return Error.unauthenticated(
        MFA_ENROLLMENT_TOKEN_INVALID, "The enrollment token is not valid.");
  }

  public static Error resetCodeInvalid() {
    return Error.validation(RESET_CODE_INVALID, "The reset code is not valid.");
  }

  public static Error sessionExpired() {
    return Error.unauthenticated(SESSION_EXPIRED, "The session has expired.");
  }

  public static Error invalidQuery(String reason) {
    return Error.validation(INVALID_QUERY, "The query is not valid: " + reason + ".");
  }

  public static Error settingInvalid() {
    return Error.validation(SETTING_INVALID, "The setting value is not valid.");
  }
}
