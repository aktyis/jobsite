package org.jobsite.cvjobanalysis.domain.service;

import java.util.Optional;
import java.util.Set;
import org.jobsite.buildingblocks.domain.ValueObject;
import org.jobsite.buildingblocks.sharedkernel.ExperienceRange;
import org.jobsite.buildingblocks.sharedkernel.OccupationCode;
import org.jobsite.cvjobanalysis.domain.model.NormalizationResult;

/** What the description analysis found: only explicit, confident statements. */
public record JobDescriptionAnalysis(
    Set<NormalizationResult> skills,
    Optional<OccupationCode> occupation,
    Optional<ExperienceRange> experience)
    implements ValueObject {
  public JobDescriptionAnalysis {
    skills = Set.copyOf(skills);
  }

  public static JobDescriptionAnalysis empty() {
    return new JobDescriptionAnalysis(Set.of(), Optional.empty(), Optional.empty());
  }
}
