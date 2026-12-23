package org.jobsite.matching.application.query;

import java.util.Map;
import java.util.Set;
import org.jobsite.buildingblocks.application.Query;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/** In-process: display percentages (at most 200 jobs). */
public record GetMatchPercentages(JobSeekerId seeker, Set<JobPostingId> jobs)
    implements Query<Map<JobPostingId, Integer>> {}
