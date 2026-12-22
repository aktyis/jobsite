package org.jobsite.matching.application.query;

import org.jobsite.buildingblocks.application.Query;
import org.jobsite.buildingblocks.contracts.Page;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;

/** The ranked candidates of a job. */
public record GetRankedCandidates(Actor actor, JobPostingId job, int page, int size)
    implements Query<Page<CandidateCardView>> {}
