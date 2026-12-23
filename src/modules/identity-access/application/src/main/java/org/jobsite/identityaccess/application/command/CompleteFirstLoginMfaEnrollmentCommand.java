package org.jobsite.identityaccess.application.command;

import org.jobsite.buildingblocks.application.Command;
import org.jobsite.identityaccess.domain.model.IssuedTokens;

/** Confirms first-login TOTP enrollment and issues tokens with MFA verified. */
public record CompleteFirstLoginMfaEnrollmentCommand(String mfaEnrollmentToken, String code)
    implements Command<IssuedTokens> {

  @Override
  public String toString() {
    return "CompleteFirstLoginMfaEnrollmentCommand[***]";
  }
}
