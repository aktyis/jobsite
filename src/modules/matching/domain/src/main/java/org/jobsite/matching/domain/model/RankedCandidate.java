package org.jobsite.matching.domain.model;

import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/** A candidate that passed the employer-side filters. */
public record RankedCandidate(JobSeekerId id, MatchScore score, FitInsight insight) {}
