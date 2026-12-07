package org.jobsite.identityaccess.application.command;

import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;

/** Admin-triggered reset SMS (AC-BC01-25). */
public record TriggerPasswordResetCommand(UserAccountId target, UserAccountId actingAdmin)
    implements Command<Void> {}
