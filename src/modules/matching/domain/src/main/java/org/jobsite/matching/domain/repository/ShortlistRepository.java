package org.jobsite.matching.domain.repository;

import java.util.List;
import java.util.Optional;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.matching.domain.model.Shortlist;

/** Shortlists by job. */
public interface ShortlistRepository {

  Optional<Shortlist> findById(JobPostingId job);

  void save(Shortlist shortlist);

  /** Shortlists holding the seeker as an entry or as a manual removal mark (purge scope). */
  List<Shortlist> findContaining(JobSeekerId seeker);

  /** First shortlist (by job id) holding the seeker as an entry (cleanup scope). */
  Optional<Shortlist> findFirstContaining(JobSeekerId seeker);

  List<Shortlist> findByEmployer(EmployerId employer);
}
