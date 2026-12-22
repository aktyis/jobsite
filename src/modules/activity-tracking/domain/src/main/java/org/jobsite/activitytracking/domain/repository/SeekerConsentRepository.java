package org.jobsite.activitytracking.domain.repository;

import java.util.Optional;
import org.jobsite.activitytracking.domain.model.SeekerConsent;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/** The consent projection, one row per seeker. */
public interface SeekerConsentRepository {

  Optional<SeekerConsent> find(JobSeekerId id);

  /** Inserts or replaces the seeker's row. */
  void save(SeekerConsent consent);

  void delete(JobSeekerId id);
}
