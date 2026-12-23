package org.jobsite.jobposting.domain.model;

import java.util.Objects;
import java.util.Set;
import org.jobsite.buildingblocks.sharedkernel.TaxonomyVersion;

/** Pending flagging of one posting for one taxonomy release (Q-BC07-P05); codes of that release. */
public record RetiredCodeFlagTask(
    org.jobsite.buildingblocks.sharedkernel.JobPostingId jobPostingId,
    TaxonomyVersion taxonomyVersion,
    Set<String> skillCodes,
    Set<String> occupationCodes) {
  public RetiredCodeFlagTask {
    Objects.requireNonNull(jobPostingId, "jobPostingId");
    Objects.requireNonNull(taxonomyVersion, "taxonomyVersion");
    skillCodes = skillCodes == null ? Set.of() : Set.copyOf(skillCodes);
    occupationCodes = occupationCodes == null ? Set.of() : Set.copyOf(occupationCodes);
  }
}
