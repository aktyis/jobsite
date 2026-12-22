package org.jobsite.matching.domain.model;

import java.util.Objects;
import org.jobsite.buildingblocks.domain.ValueObject;
import org.jobsite.buildingblocks.sharedkernel.SkillCode;

/** A skill with its importance, as in BC-09's profiles. */
public record WeightedSkill(SkillCode code, SkillImportance importance, SkillType type)
    implements ValueObject {

  public WeightedSkill {
    Objects.requireNonNull(code, "code");
    Objects.requireNonNull(importance, "importance");
    Objects.requireNonNull(type, "type");
  }
}
