package org.jobsite.backoffice.application.command;

import org.jobsite.backoffice.domain.model.CompositeAdminActionResult;
import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/** Reactivates a job seeker and enables the login. */
public record ReactivateJobSeeker(JobSeekerId jobSeekerId, Actor actor)
    implements Command<CompositeAdminActionResult> {}
