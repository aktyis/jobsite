package org.jobsite.jobseekerprofile.application.command;

import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.application.Command;

/** Removes the public link. */
public record DisablePublicProfileLinkCommand(JobSeekerId jobSeekerId) implements Command<Void> {}
