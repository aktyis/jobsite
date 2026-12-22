package org.jobsite.matching.domain.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.matching.domain.model.JobMatchingView;

/** Job projections. */
public interface JobMatchingViewRepository {

  Optional<JobMatchingView> findById(JobPostingId job);

  List<JobMatchingView> findByIds(Collection<JobPostingId> jobs);

  void save(JobMatchingView view);

  /** Recommendable jobs with a profile in id order, keyset-paged ({@code after} null = start). */
  List<JobMatchingView> findRecommendableWithProfile(JobPostingId after, int limit);

  List<JobMatchingView> findByEmployer(EmployerId employer);

  /** Sets the flag on every job of the employer; returns the ids that changed. */
  List<JobPostingId> setEmployerActive(EmployerId employer, boolean active);
}
