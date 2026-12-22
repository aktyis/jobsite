package org.jobsite.matching.application.query;

import java.time.Instant;
import java.util.Set;

/** The qualification requirement of a job. */
public record QualificationRequirementView(
    String minEducationLevel,
    Integer minYearsExperience,
    Set<String> mandatorySkillCodes,
    Instant updatedAt) {}
