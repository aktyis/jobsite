package org.jobsite.jobseekerprofile.application.command;

import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/** Self or admin reactivation. */
public record ReactivateJobSeekerCommand(JobSeekerId jobSeekerId, boolean byAdmin)
    implements Command<Void> {}
