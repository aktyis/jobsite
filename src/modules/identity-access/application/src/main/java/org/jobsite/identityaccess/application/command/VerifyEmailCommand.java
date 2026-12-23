package org.jobsite.identityaccess.application.command;

import org.jobsite.buildingblocks.application.Command;

/** Marks the email verified with the link token (single use). */
public record VerifyEmailCommand(String token) implements Command<Void> {

  @Override
  public String toString() {
    return "VerifyEmailCommand[***]";
  }
}
