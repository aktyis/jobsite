package org.jobsite.matching.application.command;

import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;

/** #51. */
public record ReactivateEmployerJobs(EmployerId id) implements Command<Integer> {}
