package org.jobsite.employer.application.command;

import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;

/** Aligns the employer with its latest request (system, Saga §3.2 step 4). */
public record SyncEmployerVerificationStatusCommand(EmployerId employerId)
    implements Command<Void> {}
