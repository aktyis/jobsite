package org.jobsite.identityaccess.application.command;

import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.Actor;

/** The caller changes the password (AC-BC01-33). */
@SuppressWarnings("ArrayRecordComponent") // char[] so the secrets can be cleared
public record ChangePasswordCommand(Actor actor, char[] currentPassword, char[] newPassword)
    implements Command<Void> {

  @Override
  public String toString() {
    return "ChangePasswordCommand[" + actor + ", ***]";
  }
}
