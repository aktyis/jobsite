package org.jobsite.cvjobanalysis.domain.model;

import java.util.HashSet;
import java.util.Set;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.sharedkernel.SkillCode;

/** Shared checks of INV-BC09-16 for both profile kinds. */
final class SkillSets {

  private SkillSets() {}

  /** The first violation of "right importance side, one entry per code", or null. */
  static Error violation(Set<WeightedSkill> skills, boolean seekerSide) {
    Set<SkillCode> seen = new HashSet<>();
    for (WeightedSkill s : skills) {
      if (s.importance().isSeekerSide() != seekerSide) {
        return CvJobAnalysisErrors.importanceNotAllowed(
            s.importance() + " in a " + (seekerSide ? "seeker" : "job") + " profile");
      }
      if (!seen.add(s.skillCode())) {
        return CvJobAnalysisErrors.duplicateSkill();
      }
    }
    return null;
  }
}
