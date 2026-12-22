package org.jobsite.matching.acceptance.support;

import java.util.Optional;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.matching.domain.model.JobQualificationRequirement;
import org.jobsite.matching.domain.repository.JobQualificationRequirementRepository;

public final class InMemoryJobQualificationRequirementRepository
    extends MapStore<JobPostingId, JobQualificationRequirement>
    implements JobQualificationRequirementRepository {

  @Override
  public Optional<JobQualificationRequirement> findById(JobPostingId job) {
    return Optional.ofNullable(rows.get(job));
  }

  @Override
  public void save(JobQualificationRequirement requirement) {
    rows.put(requirement.id(), requirement);
    countSave();
  }
}
