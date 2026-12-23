package org.jobsite.matching.domain.model;

/** The six scoring criteria (FR-71), declared in the order used for ties. */
public enum MatchingCriterion {
  SKILLS,
  EDUCATION,
  TRAINING,
  LOCATION,
  EXPERIENCE,
  SALARY
}
