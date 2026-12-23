package org.jobsite.matching.application.command;

import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/** Manual shortlist entry. */
public record AddToShortlist(Actor actor, JobPostingId job, JobSeekerId seeker)
    implements Command<Void> {}
