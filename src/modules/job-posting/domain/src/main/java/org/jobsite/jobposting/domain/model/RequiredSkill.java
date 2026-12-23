package org.jobsite.jobposting.domain.model;

import java.util.Objects;
import org.jobsite.buildingblocks.sharedkernel.SkillCode;

public record RequiredSkill(SkillCode code, SkillImportance importance) {
  public RequiredSkill {
    Objects.requireNonNull(code, "code");
    Objects.requireNonNull(importance, "importance");
  }
}
