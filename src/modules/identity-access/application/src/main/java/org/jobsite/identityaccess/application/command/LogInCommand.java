package org.jobsite.identityaccess.application.command;

import org.jobsite.buildingblocks.application.Command;

/** Login with email or mobile and password (UC2). */
@SuppressWarnings("ArrayRecordComponent") // char[] so the secret can be cleared
public record LogInCommand(String loginName, char[] password, String sourceIp, String userAgent)
    implements Command<LogInOutcome> {

  @Override
  public String toString() {
    return "LogInCommand[***]";
  }
}
