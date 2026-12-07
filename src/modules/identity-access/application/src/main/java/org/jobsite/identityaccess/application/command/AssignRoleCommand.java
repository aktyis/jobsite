package org.jobsite.identityaccess.application.command;

import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.Role;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;

/** Admin assigns a staff role (AC-BC01-27). */
public record AssignRoleCommand(UserAccountId target, Role role, UserAccountId actingAdmin)
    implements Command<Void> {}
