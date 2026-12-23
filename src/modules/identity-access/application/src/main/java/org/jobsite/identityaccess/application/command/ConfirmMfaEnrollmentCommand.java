package org.jobsite.identityaccess.application.command;

import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.Actor;

/** Confirms the caller's TOTP enrollment with a code. */
public record ConfirmMfaEnrollmentCommand(Actor actor, String code) implements Command<Void> {

  @Override
  public String toString() {
    return "ConfirmMfaEnrollmentCommand[" + actor + ", ***]";
  }
}
