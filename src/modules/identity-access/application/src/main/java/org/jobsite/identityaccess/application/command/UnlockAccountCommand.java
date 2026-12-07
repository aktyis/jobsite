package org.jobsite.identityaccess.application.command;

import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;

/** Admin unlocks a locked account (AC-BC01-25). */
public record UnlockAccountCommand(UserAccountId target, UserAccountId actingAdmin)
    implements Command<Void> {}
