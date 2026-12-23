package org.jobsite.identityaccess.application.command;

import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;

/** Admin disables login; idempotent (AC-BC01-36, G-XQ-11). */
public record DisableUserAccountCommand(
    UserAccountId target, UserAccountId actingAdmin, String reasonCode) implements Command<Void> {}
