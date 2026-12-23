package org.jobsite.matching.domain.repository;

import java.util.Optional;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.matching.domain.model.MatchOutcome;

/** Outcome feedback per (seeker, job). */
public interface MatchOutcomeRepository {

  Optional<MatchOutcome> find(JobSeekerId seeker, JobPostingId job);

  void save(MatchOutcome outcome);

  int deleteBySeeker(JobSeekerId seeker);
}
