package org.jobsite.applicationtracking.domain.repository;

import java.util.Optional;
import org.jobsite.applicationtracking.domain.model.ApplicantVisibility;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/** One row per seeker (INV-BC13-16). */
public interface ApplicantVisibilityRepository {

  Optional<ApplicantVisibility> find(JobSeekerId seeker);

  /** Inserts or replaces the row of the seeker. */
  void save(ApplicantVisibility visibility);

  void delete(JobSeekerId seeker);
}
