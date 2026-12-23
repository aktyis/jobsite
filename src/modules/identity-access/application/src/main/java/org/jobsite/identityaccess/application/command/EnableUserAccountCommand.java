package org.jobsite.identityaccess.application.command;

import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;

/** Admin re-enables login; idempotent (AC-BC01-36, G-XQ-11). */
public record EnableUserAccountCommand(UserAccountId target, UserAccountId actingAdmin)
    implements Command<Void> {}
