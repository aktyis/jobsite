package org.jobsite.jobdiscovery.application.command;

import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/** #8: deletes everything of one seeker and records the tombstone. */
public record PurgeSeekerData(JobSeekerId seeker) implements Command<Void> {}
