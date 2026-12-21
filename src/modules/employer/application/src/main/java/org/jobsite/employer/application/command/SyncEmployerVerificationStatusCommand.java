package org.jobsite.employer.application.command;

import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.application.Command;

/** Aligns the employer with its latest request (system, Saga §3.2 step 4). */
public record SyncEmployerVerificationStatusCommand(EmployerId employerId) implements Command<Void> {}
