package org.jobsite.identityaccess.application.command;

/** What the user scans or types to add the TOTP secret to an authenticator app. */
public record MfaEnrollmentView(String otpauthUri, String secretForManualEntry) {

  @Override
  public String toString() {
    return "MfaEnrollmentView[***]";
  }
}
