package org.jobsite.jobseekerprofile.application.command;

import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/** Removes the public link. */
public record DisablePublicProfileLinkCommand(JobSeekerId jobSeekerId) implements Command<Void> {}
