package org.jobsite.matching.application.command;

import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/** One aggregate per call; true while more remain. */
public record CleanUpSeekerMemberships(JobSeekerId seeker) implements Command<Boolean> {}
