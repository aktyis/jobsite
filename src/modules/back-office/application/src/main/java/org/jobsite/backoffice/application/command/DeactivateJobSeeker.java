package org.jobsite.backoffice.application.command;

import org.jobsite.backoffice.domain.model.CompositeAdminActionResult;
import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/** Deactivates a job seeker and disables the login. */
public record DeactivateJobSeeker(JobSeekerId jobSeekerId, String reason, Actor actor)
    implements Command<CompositeAdminActionResult> {}
