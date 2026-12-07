package org.jobsite.identityaccess.application.command;

import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.Language;

/** Creates the first STAFF ADMIN when no account holds ADMIN (AC-BC01-41); else a no-op. */
public record EnsureBootstrapAdminCommand(String email, String mobile, Language preferredLanguage)
    implements Command<Void> {

  @Override
  public String toString() {
    return "EnsureBootstrapAdminCommand[***]";
  }
}
