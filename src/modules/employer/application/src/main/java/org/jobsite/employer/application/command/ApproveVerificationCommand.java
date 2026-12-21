package org.jobsite.employer.application.command;

import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.buildingblocks.application.Command;

/** Officer approval (via BC-14). */
public record ApproveVerificationCommand(EmployerId employerId, UserAccountId officerId) implements Command<Void> {}
