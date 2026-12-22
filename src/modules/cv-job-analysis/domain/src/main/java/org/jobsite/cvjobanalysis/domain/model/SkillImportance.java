package org.jobsite.cvjobanalysis.domain.model;

import org.jobsite.buildingblocks.domain.ValueObject;

/** How much a skill matters: PRIMARY / SECONDARY for seekers, REQUIRED / PREFERRED for jobs. */
public enum SkillImportance implements ValueObject {
  PRIMARY(true),
  SECONDARY(true),
  REQUIRED(false),
  PREFERRED(false);

  private final boolean seekerSide;

  SkillImportance(boolean seekerSide) {
    this.seekerSide = seekerSide;
  }

  /** True for PRIMARY and SECONDARY, false for REQUIRED and PREFERRED. */
  public boolean isSeekerSide() {
    return seekerSide;
  }
}
