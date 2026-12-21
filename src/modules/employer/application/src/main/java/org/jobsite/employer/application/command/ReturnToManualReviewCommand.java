package org.jobsite.employer.application.command;

import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;

/** Back from CONTACTED to MANUAL_REVIEW (via BC-14). */
public record ReturnToManualReviewCommand(EmployerId employerId, UserAccountId officerId)
    implements Command<Void> {}
