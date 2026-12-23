package org.jobsite.applicationtracking.application.command;

import org.jobsite.applicationtracking.domain.model.ApplyOutcome;
import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;

/** US-82: the signed-in seeker applies to a job. */
public record ApplyToJob(JobPostingId jobPostingId, Actor actor) implements Command<ApplyOutcome> {}
