package org.jobsite.employer.application.command;

import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;

/** The officer contacted the employer (via BC-14). */
public record MarkContactedCommand(EmployerId employerId, UserAccountId officerId, String note)
    implements Command<Void> {}
