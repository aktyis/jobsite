package org.jobsite.jobseekerprofile.application.command;

import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.application.Command;

/** Self or admin reactivation. */
public record ReactivateJobSeekerCommand(JobSeekerId jobSeekerId, boolean byAdmin) implements Command<Void> {}
