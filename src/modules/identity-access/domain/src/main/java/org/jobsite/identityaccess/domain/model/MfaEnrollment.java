package org.jobsite.identityaccess.domain.model;

/**
 * A started TOTP enrollment; masked in {@code toString()}.
 *
 * @param otpauthUri the {@code otpauth://totp/...} URI for the authenticator app
 * @param secretForManualEntry the base32 secret
 */
public record MfaEnrollment(String otpauthUri, String secretForManualEntry) {

  @Override
  public String toString() {
    return "MfaEnrollment[***]";
  }
}
