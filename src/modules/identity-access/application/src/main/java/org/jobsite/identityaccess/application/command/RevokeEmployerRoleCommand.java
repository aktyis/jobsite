package org.jobsite.identityaccess.application.command;

import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.Role;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;

/** BC-05 revokes an employer role; a role not held is a no-op (Q-BC01-P11). */
public record RevokeEmployerRoleCommand(UserAccountId target, Role role) implements Command<Void> {}
