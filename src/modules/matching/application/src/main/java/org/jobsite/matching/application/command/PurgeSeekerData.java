package org.jobsite.matching.application.command;

import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/** #8: deletes everything of the seeker and records the tombstone. */
public record PurgeSeekerData(JobSeekerId seeker) implements Command<Integer> {}
