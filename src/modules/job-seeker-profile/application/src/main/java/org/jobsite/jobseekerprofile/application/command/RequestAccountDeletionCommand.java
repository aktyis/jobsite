package org.jobsite.jobseekerprofile.application.command;

import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/** Starts the account deletion (US-52). */
public record RequestAccountDeletionCommand(JobSeekerId jobSeekerId, boolean confirmed)
    implements Command<Void> {}
