package org.jobsite.identityaccess.application.command;

import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.Actor;

/**
 * The caller changes the password (AC-BC01-33); every other open session of the account is ended
 * (review S4). {@code currentSessionRef} is the caller's session reference, kept open, or {@code
 * null}.
 */
@SuppressWarnings("ArrayRecordComponent") // char[] so the secrets can be cleared
public record ChangePasswordCommand(
    Actor actor, char[] currentPassword, char[] newPassword, String currentSessionRef)
    implements Command<Void> {

  /** Without a session to keep. */
  public ChangePasswordCommand(Actor actor, char[] currentPassword, char[] newPassword) {
    this(actor, currentPassword, newPassword, null);
  }

  @Override
  public String toString() {
    return "ChangePasswordCommand[" + actor + ", ***]";
  }
}
