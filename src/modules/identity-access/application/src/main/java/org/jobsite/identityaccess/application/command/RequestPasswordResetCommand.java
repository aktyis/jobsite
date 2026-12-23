package org.jobsite.identityaccess.application.command;

import org.jobsite.buildingblocks.application.Command;

/** Self-service reset request; always succeeds the same way (INV-BC01-08). */
public record RequestPasswordResetCommand(String loginName) implements Command<Void> {

  @Override
  public String toString() {
    return "RequestPasswordResetCommand[***]";
  }
}
