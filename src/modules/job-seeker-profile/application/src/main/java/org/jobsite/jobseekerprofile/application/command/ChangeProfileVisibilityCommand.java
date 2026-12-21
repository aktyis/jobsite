package org.jobsite.jobseekerprofile.application.command;

import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.jobseekerprofile.domain.model.ProfileVisibility;

/** PUBLIC or PRIVATE (US-17). */
public record ChangeProfileVisibilityCommand(JobSeekerId jobSeekerId, ProfileVisibility visibility)
    implements Command<Void> {}
