package org.jobsite.cvjobanalysis.domain.service;

import java.util.List;
import java.util.Set;
import org.jobsite.buildingblocks.domain.ValueObject;
import org.jobsite.buildingblocks.sharedkernel.SkillCode;
import org.jobsite.cvjobanalysis.domain.model.ExcludedProfileItem;
import org.jobsite.cvjobanalysis.domain.model.InferredField;
import org.jobsite.cvjobanalysis.domain.model.JobRequirementProfile;

/** The job profile, what was inferred and the items kept out of it. */
public record JobProfileBuild(
    JobRequirementProfile profile,
    Set<SkillCode> inferredCodes,
    Set<InferredField> inferredFields,
    List<ExcludedProfileItem> excluded)
    implements ValueObject {
  public JobProfileBuild {
    inferredCodes = Set.copyOf(inferredCodes);
    inferredFields = Set.copyOf(inferredFields);
    excluded = List.copyOf(excluded);
  }
}
