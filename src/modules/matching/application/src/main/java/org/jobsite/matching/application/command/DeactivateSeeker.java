package org.jobsite.matching.application.command;

import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/** #9. */
public record DeactivateSeeker(JobSeekerId id) implements Command<Void> {}
