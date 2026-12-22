package org.jobsite.jobposting.application.query;

import org.jobsite.buildingblocks.application.Query;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;

public record GetJobPostingQuery(Actor actor, JobPostingId id)
    implements Query<JobPostingDetailsView> {}
