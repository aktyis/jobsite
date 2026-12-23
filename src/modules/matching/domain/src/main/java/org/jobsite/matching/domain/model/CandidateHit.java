package org.jobsite.matching.domain.model;

import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/** One search hit; {@code matchPercentage} is null without a {@code forJob} or without a match. */
public record CandidateHit(JobSeekerId id, int matchedSkillCount, Integer matchPercentage) {}
