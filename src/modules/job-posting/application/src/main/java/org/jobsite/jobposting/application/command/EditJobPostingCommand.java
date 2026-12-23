package org.jobsite.jobposting.application.command;

import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.jobposting.domain.model.JobPostingDetails;

public record EditJobPostingCommand(
    Actor actor, JobPostingId id, JobPostingDetails details, long expectedVersion)
    implements Command<Void> {}
