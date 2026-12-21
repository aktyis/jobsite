package org.jobsite.employer.application.command;

import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;

/** Revokes a verification (officer or admin via BC-14). */
public record RevokeVerificationCommand(EmployerId id, UserAccountId actingStaff, String reason)
    implements Command<Void> {}
