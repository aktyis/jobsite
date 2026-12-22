package org.jobsite.matching.application.command;

import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/** Removes a seeker from a shortlist and remembers the removal. */
public record RemoveFromShortlist(Actor actor, JobPostingId job, JobSeekerId seeker)
    implements Command<Void> {}
