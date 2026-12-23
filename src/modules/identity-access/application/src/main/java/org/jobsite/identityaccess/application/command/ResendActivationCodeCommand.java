package org.jobsite.identityaccess.application.command;

import org.jobsite.buildingblocks.application.Command;

/** Sends a new activation code (rate limited, INV-BC01-06). */
public record ResendActivationCodeCommand(String mobile) implements Command<Void> {

  @Override
  public String toString() {
    return "ResendActivationCodeCommand[***]";
  }
}
