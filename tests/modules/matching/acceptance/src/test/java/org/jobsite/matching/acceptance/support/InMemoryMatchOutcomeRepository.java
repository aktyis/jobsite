package org.jobsite.matching.acceptance.support;

import java.util.List;
import java.util.Optional;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.matching.domain.model.MatchOutcome;
import org.jobsite.matching.domain.repository.MatchOutcomeRepository;

public final class InMemoryMatchOutcomeRepository extends MapStore<List<Object>, MatchOutcome>
    implements MatchOutcomeRepository {

  private static List<Object> key(JobSeekerId s, JobPostingId j) {
    return List.of(s, j);
  }

  public List<MatchOutcome> of(JobSeekerId seeker) {
    return rows.values().stream().filter(o -> o.jobSeekerId().equals(seeker)).toList();
  }

  @Override
  public Optional<MatchOutcome> find(JobSeekerId seeker, JobPostingId job) {
    return Optional.ofNullable(rows.get(key(seeker, job)));
  }

  @Override
  public void save(MatchOutcome outcome) {
    rows.put(key(outcome.jobSeekerId(), outcome.jobPostingId()), outcome);
    countSave();
  }

  @Override
  public int deleteBySeeker(JobSeekerId seeker) {
    int before = rows.size();
    rows.values().removeIf(o -> o.jobSeekerId().equals(seeker));
    return before - rows.size();
  }
}
