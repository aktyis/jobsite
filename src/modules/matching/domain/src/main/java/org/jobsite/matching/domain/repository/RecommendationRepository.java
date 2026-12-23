package org.jobsite.matching.domain.repository;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.matching.domain.model.Recommendation;

/** Recommendations. "Open" means ISSUED or VIEWED. */
public interface RecommendationRepository {

  Optional<Recommendation> findOpenInApp(JobSeekerId seeker, JobPostingId job);

  List<Recommendation> findOpenByPair(JobSeekerId seeker, JobPostingId job);

  /** Jobs of WEEKLY_DIGEST recommendations with {@code batchWeek >= sinceWeek}. */
  Set<JobPostingId> findRecentlyRecommended(JobSeekerId seeker, LocalDate sinceWeek);

  /** Jobs of DISMISSED recommendations of any channel. */
  Set<JobPostingId> findDismissed(JobSeekerId seeker);

  void save(Recommendation recommendation);

  void saveAll(Collection<Recommendation> recommendations);

  int deleteBySeeker(JobSeekerId seeker);
}
