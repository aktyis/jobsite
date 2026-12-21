package org.jobsite.jobseekerprofile.application.command;

import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.application.Command;

/** INV-15 purge once the deletion process COMPLETED (reconciler backstop). */
public record MarkJobSeekerDeletedCommand(JobSeekerId jobSeekerId) implements Command<Void> {}
