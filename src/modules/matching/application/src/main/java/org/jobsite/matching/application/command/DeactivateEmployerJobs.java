package org.jobsite.matching.application.command;

import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;

/** #21d. */
public record DeactivateEmployerJobs(EmployerId id) implements Command<Integer> {}
