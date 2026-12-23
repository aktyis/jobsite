package org.jobsite.jobposting.application.command;

import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.jobposting.domain.model.JobPostingDetails;

public record CreateJobPostingCommand(Actor actor, JobPostingDetails details)
    implements Command<JobPostingId> {}
