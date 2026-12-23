package org.jobsite.identityaccess.application.command;

import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.Role;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;

/** BC-05 grants an employer role; the actor comes from the message context (XR-13b, INV-20). */
public record GrantEmployerRoleCommand(UserAccountId target, Role role) implements Command<Void> {}
