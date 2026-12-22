package org.jobsite.matching.application.query;

import org.jobsite.buildingblocks.application.Query;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/** Why one candidate fits one job. */
public record GetCandidateFit(Actor actor, JobPostingId job, JobSeekerId seeker)
    implements Query<CandidateCardView> {}
