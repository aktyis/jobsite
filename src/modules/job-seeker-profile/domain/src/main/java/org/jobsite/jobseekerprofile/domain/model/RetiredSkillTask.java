package org.jobsite.jobseekerprofile.domain.model;

import java.time.Instant;
import java.util.Objects;
import java.util.Set;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.SkillCode;
import org.jobsite.buildingblocks.sharedkernel.TaxonomyVersion;

/** One seeker to flag for one taxonomy release (Q-BC04-PL-03). */
public record RetiredSkillTask(
    JobSeekerId jobSeekerId,
    TaxonomyVersion taxonomyVersion,
    Set<SkillCode> skillCodes,
    Instant createdAt) {

  public RetiredSkillTask {
    Objects.requireNonNull(jobSeekerId, "jobSeekerId");
    Objects.requireNonNull(taxonomyVersion, "taxonomyVersion");
    skillCodes = Set.copyOf(skillCodes);
  }
}
