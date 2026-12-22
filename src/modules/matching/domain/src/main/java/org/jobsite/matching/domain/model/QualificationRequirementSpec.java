package org.jobsite.matching.domain.model;

import org.jobsite.buildingblocks.sharedkernel.SkillCode;

/**
 * Does a seeker meet a job's minimums? Unknown seeker data never satisfies a set minimum (G-XQ-29,
 * BC11-Q15); an empty requirement is always satisfied.
 */
public final class QualificationRequirementSpec {

  private QualificationRequirementSpec() {}

  public static boolean isSatisfiedBy(JobQualificationRequirement r, SeekerMatchingProfile p) {
    if (r.minEducationLevel() != null
        && (p.educationLevel() == null || !p.educationLevel().isAtLeast(r.minEducationLevel()))) {
      return false;
    }
    if (r.minYearsExperience() != null
        && (p.experience() == null || p.experience().totalYears() < r.minYearsExperience())) {
      return false;
    }
    if (!r.mandatorySkills().isEmpty()) {
      var seekerSkills = p.skills().stream().map(WeightedSkill::code).toList();
      for (SkillCode required : r.mandatorySkills()) {
        if (!seekerSkills.contains(required)) {
          return false;
        }
      }
    }
    return true;
  }
}
