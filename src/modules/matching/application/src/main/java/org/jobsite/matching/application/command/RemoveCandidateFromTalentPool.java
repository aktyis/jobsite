package org.jobsite.matching.application.command;

import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/** Removes a candidate from the talent pool. */
public record RemoveCandidateFromTalentPool(Actor actor, JobSeekerId seeker)
    implements Command<Void> {}
