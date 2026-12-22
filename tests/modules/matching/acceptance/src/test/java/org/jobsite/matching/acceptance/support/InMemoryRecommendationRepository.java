package org.jobsite.matching.acceptance.support;

import java.time.LocalDate;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.matching.domain.model.Recommendation;
import org.jobsite.matching.domain.model.RecommendationChannel;
import org.jobsite.matching.domain.model.RecommendationId;
import org.jobsite.matching.domain.model.RecommendationState;
import org.jobsite.matching.domain.repository.RecommendationRepository;

/**
 * Recommendations by id. "Open" = ISSUED or VIEWED. {@code findRecentlyRecommended} = jobs of this
 * seeker's WEEKLY_DIGEST recommendations with {@code batchWeek >= sinceWeek}; {@code findDismissed}
 * = jobs of DISMISSED recommendations of any channel (seam TS-8).
 */
public final class InMemoryRecommendationRepository
    extends MapStore<RecommendationId, Recommendation> implements RecommendationRepository {

  public List<Recommendation> all() {
    return List.copyOf(rows.values());
  }

  public List<Recommendation> of(JobSeekerId seeker) {
    return rows.values().stream().filter(r -> r.jobSeekerId().equals(seeker)).toList();
  }

  public List<Recommendation> of(JobSeekerId seeker, RecommendationChannel channel) {
    return of(seeker).stream().filter(r -> r.channel() == channel).toList();
  }

  private static boolean open(Recommendation r) {
    return r.state() == RecommendationState.ISSUED || r.state() == RecommendationState.VIEWED;
  }

  @Override
  public Optional<Recommendation> findOpenInApp(JobSeekerId seeker, JobPostingId job) {
    return findOpenByPair(seeker, job).stream()
        .filter(r -> r.channel() == RecommendationChannel.IN_APP)
        .findFirst();
  }

  @Override
  public List<Recommendation> findOpenByPair(JobSeekerId seeker, JobPostingId job) {
    return rows.values().stream()
        .filter(r -> r.jobSeekerId().equals(seeker) && r.jobPostingId().equals(job) && open(r))
        .toList();
  }

  @Override
  public Set<JobPostingId> findRecentlyRecommended(JobSeekerId seeker, LocalDate sinceWeek) {
    Set<JobPostingId> out = new HashSet<>();
    for (Recommendation r : of(seeker, RecommendationChannel.WEEKLY_DIGEST)) {
      if (!r.batchWeek().isBefore(sinceWeek)) {
        out.add(r.jobPostingId());
      }
    }
    return out;
  }

  @Override
  public Set<JobPostingId> findDismissed(JobSeekerId seeker) {
    Set<JobPostingId> out = new HashSet<>();
    for (Recommendation r : of(seeker)) {
      if (r.state() == RecommendationState.DISMISSED) {
        out.add(r.jobPostingId());
      }
    }
    return out;
  }

  @Override
  public void save(Recommendation recommendation) {
    rows.put(recommendation.id(), recommendation);
    countSave();
  }

  @Override
  public void saveAll(Collection<Recommendation> recommendations) {
    recommendations.forEach(r -> rows.put(r.id(), r));
    countSave();
  }

  @Override
  public int deleteBySeeker(JobSeekerId seeker) {
    int before = rows.size();
    rows.values().removeIf(r -> r.jobSeekerId().equals(seeker));
    return before - rows.size();
  }
}
