package org.jobsite.jobseekerprofile.application.command;

import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.application.Command;

/** Self or admin deactivation. */
public record DeactivateJobSeekerCommand(JobSeekerId jobSeekerId, String reason, boolean byAdmin, boolean confirmed) implements Command<Void> {}
