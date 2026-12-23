package org.jobsite.identityaccess.application.command;

import java.util.Set;
import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.Role;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;

/** ADMIN creates a STAFF account (ACTIVE, no password, set-password SMS; AC-BC01-37). */
public record CreateStaffAccountCommand(
    String email, String mobile, Set<Role> roles, Language preferredLanguage, Actor actor)
    implements Command<UserAccountId> {

  public CreateStaffAccountCommand {
    roles = roles == null ? Set.of() : Set.copyOf(roles);
  }

  @Override
  public String toString() {
    return "CreateStaffAccountCommand[" + roles + "]";
  }
}
