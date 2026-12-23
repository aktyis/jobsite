package org.jobsite.identityaccess.application.command;

import org.jobsite.buildingblocks.application.Command;

/** Starts TOTP enrollment with a first-login enrollment token. */
public record BeginFirstLoginMfaEnrollmentCommand(String mfaEnrollmentToken)
    implements Command<MfaEnrollmentView> {

  @Override
  public String toString() {
    return "BeginFirstLoginMfaEnrollmentCommand[***]";
  }
}
