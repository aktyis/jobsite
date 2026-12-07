package org.jobsite.identityaccess.application.command;

import org.jobsite.buildingblocks.application.Command;

/** Activates a pending account with the SMS code (package §10, worked slice §14.1). */
public record VerifyActivationCodeCommand(String mobile, String code) implements Command<Void> {

  @Override
  public String toString() {
    return "VerifyActivationCodeCommand[***]";
  }
}
