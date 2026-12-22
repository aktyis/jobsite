package org.jobsite.matching.application.query;

import java.util.List;
import org.jobsite.buildingblocks.application.Query;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.matching.domain.model.RecommendedJob;

/** In-process: the recommended jobs of a seeker. */
public record GetRecommendedJobs(JobSeekerId seeker, int limit)
    implements Query<List<RecommendedJob>> {}
