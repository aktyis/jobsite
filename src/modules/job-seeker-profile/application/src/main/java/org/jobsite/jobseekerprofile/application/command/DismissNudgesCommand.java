package org.jobsite.jobseekerprofile.application.command;

import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.application.Command;

/** Hides completeness nudges. */
public record DismissNudgesCommand(JobSeekerId jobSeekerId) implements Command<Void> {}
