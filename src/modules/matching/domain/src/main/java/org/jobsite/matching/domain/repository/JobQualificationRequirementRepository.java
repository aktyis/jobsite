package org.jobsite.matching.domain.repository;

import java.util.Optional;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.matching.domain.model.JobQualificationRequirement;

/** Qualification requirements by job. */
public interface JobQualificationRequirementRepository {

  Optional<JobQualificationRequirement> findById(JobPostingId job);

  void save(JobQualificationRequirement requirement);
}
