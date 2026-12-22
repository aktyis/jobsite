package org.jobsite.cvjobanalysis.domain.model;

import java.util.Objects;
import org.jobsite.buildingblocks.sharedkernel.SkillCode;

/** A SKILL field normalized to a taxonomy skill code. */
public record NormalizedSkill(SkillCode code) implements NormalizedValue {

  public NormalizedSkill {
    Objects.requireNonNull(code, "code");
  }
}
