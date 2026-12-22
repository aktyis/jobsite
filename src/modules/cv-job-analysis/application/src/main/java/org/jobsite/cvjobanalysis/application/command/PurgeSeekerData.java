package org.jobsite.cvjobanalysis.application.command;

import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/** System command (package section 10). */
public record PurgeSeekerData(JobSeekerId jobSeekerId) implements Command<Integer> {}
