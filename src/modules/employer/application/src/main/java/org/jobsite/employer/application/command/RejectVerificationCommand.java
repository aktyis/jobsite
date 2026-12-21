package org.jobsite.employer.application.command;

import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;

/** Officer rejection with reason (via BC-14). */
public record RejectVerificationCommand(
    EmployerId employerId, UserAccountId officerId, String reason) implements Command<Void> {}
