package org.jobsite.employer.application.command;

import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;

/** Officer approval (via BC-14). */
public record ApproveVerificationCommand(EmployerId employerId, UserAccountId officerId)
    implements Command<Void> {}
