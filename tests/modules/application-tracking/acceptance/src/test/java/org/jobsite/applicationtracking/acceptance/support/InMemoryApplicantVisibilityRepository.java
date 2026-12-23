package org.jobsite.applicationtracking.acceptance.support;

import java.util.Optional;
import org.jobsite.applicationtracking.domain.model.ApplicantVisibility;
import org.jobsite.applicationtracking.domain.repository.ApplicantVisibilityRepository;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/** In-memory {@code applicant_visibility}: one row per seeker (INV-BC13-16). */
public final class InMemoryApplicantVisibilityRepository
    extends MapStore<JobSeekerId, ApplicantVisibility> implements ApplicantVisibilityRepository {

  @Override
  public Optional<ApplicantVisibility> find(JobSeekerId seeker) {
    return Optional.ofNullable(rows.get(seeker));
  }

  @Override
  public void save(ApplicantVisibility visibility) {
    rows.put(visibility.jobSeekerId(), visibility);
    countSave();
  }

  @Override
  public void delete(JobSeekerId seeker) {
    rows.remove(seeker);
  }

  public int size() {
    return rows.size();
  }

  public boolean isHidden(JobSeekerId seeker) {
    ApplicantVisibility v = rows.get(seeker);
    return v != null && v.hidden();
  }
}
