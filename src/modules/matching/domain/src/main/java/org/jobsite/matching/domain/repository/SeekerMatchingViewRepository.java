package org.jobsite.matching.domain.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.matching.domain.model.SeekerMatchingView;

/** Seeker projections; keyset paging in id order ({@code after} null = from the start). */
public interface SeekerMatchingViewRepository {

  Optional<SeekerMatchingView> findById(JobSeekerId seeker);

  List<SeekerMatchingView> findByIds(Collection<JobSeekerId> seekers);

  void save(SeekerMatchingView view);

  List<SeekerMatchingView> findActiveWithProfile(JobSeekerId after, int limit);

  List<JobSeekerId> findAllIds(JobSeekerId after, int limit);

  int delete(JobSeekerId seeker);
}
