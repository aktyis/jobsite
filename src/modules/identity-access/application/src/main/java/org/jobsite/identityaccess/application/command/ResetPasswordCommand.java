package org.jobsite.identityaccess.application.command;

import org.jobsite.buildingblocks.application.Command;

/** Sets a new password with the SMS reset code (AC-BC01-17, 18). */
@SuppressWarnings("ArrayRecordComponent") // char[] so the secret can be cleared
public record ResetPasswordCommand(String loginName, String code, char[] newPassword)
    implements Command<Void> {

  @Override
  public String toString() {
    return "ResetPasswordCommand[***]";
  }
}
