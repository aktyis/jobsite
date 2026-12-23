package org.jobsite.identityaccess.application.command;

import org.jobsite.buildingblocks.application.Command;
import org.jobsite.identityaccess.domain.model.IssuedTokens;

/** Second login step: the TOTP code for an MFA challenge token. */
public record VerifyMfaCodeCommand(String mfaChallengeToken, String code)
    implements Command<IssuedTokens> {

  @Override
  public String toString() {
    return "VerifyMfaCodeCommand[***]";
  }
}
