package org.jobsite.matching.acceptance.support;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.matching.domain.model.JobMatchingView;
import org.jobsite.matching.domain.repository.JobMatchingViewRepository;

/**
 * Job projections. {@code setEmployerActive} replaces each changed view by {@code
 * view.withEmployerActive(flag)} (seam TS-6: an immutable copy, or the same mutated instance) and
 * returns the ids that changed.
 */
public final class InMemoryJobMatchingViewRepository extends MapStore<JobPostingId, JobMatchingView>
    implements JobMatchingViewRepository {

  public List<JobMatchingView> all() {
    return List.copyOf(rows.values());
  }

  @Override
  public Optional<JobMatchingView> findById(JobPostingId job) {
    return Optional.ofNullable(rows.get(job));
  }

  @Override
  public List<JobMatchingView> findByIds(Collection<JobPostingId> jobs) {
    return jobs.stream().map(rows::get).filter(java.util.Objects::nonNull).toList();
  }

  @Override
  public void save(JobMatchingView view) {
    rows.put(view.jobPostingId(), view);
    countSave();
  }

  private static String key(JobPostingId id) {
    return id.value().toString();
  }

  @Override
  public List<JobMatchingView> findRecommendableWithProfile(JobPostingId after, int limit) {
    return rows.values().stream()
        .filter(v -> v.recommendable())
        .filter(v -> after == null || key(v.jobPostingId()).compareTo(key(after)) > 0)
        .sorted(Comparator.comparing(v -> key(v.jobPostingId())))
        .limit(limit)
        .toList();
  }

  @Override
  public List<JobMatchingView> findByEmployer(EmployerId employer) {
    return rows.values().stream()
        .filter(v -> employer.equals(v.employerId()))
        .sorted(Comparator.comparing(v -> key(v.jobPostingId())))
        .toList();
  }

  @Override
  public List<JobPostingId> setEmployerActive(EmployerId employer, boolean active) {
    List<JobPostingId> changed = new ArrayList<>();
    for (JobMatchingView v : findByEmployer(employer)) {
      if (v.employerActive() != active) {
        rows.put(v.jobPostingId(), v.withEmployerActive(active));
        changed.add(v.jobPostingId());
      }
    }
    return changed;
  }
}
