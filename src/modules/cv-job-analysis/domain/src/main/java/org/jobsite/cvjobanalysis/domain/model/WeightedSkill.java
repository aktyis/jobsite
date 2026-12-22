package org.jobsite.cvjobanalysis.domain.model;

import java.util.Objects;
import org.jobsite.buildingblocks.domain.ValueObject;
import org.jobsite.buildingblocks.sharedkernel.SkillCode;

/** A skill code with its importance and type. */
public record WeightedSkill(SkillCode skillCode, SkillImportance importance, SkillType skillType)
    implements ValueObject {

  public WeightedSkill {
    Objects.requireNonNull(skillCode, "skillCode");
    Objects.requireNonNull(importance, "importance");
    Objects.requireNonNull(skillType, "skillType");
  }
}
