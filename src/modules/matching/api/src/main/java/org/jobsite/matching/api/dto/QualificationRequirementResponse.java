package org.jobsite.matching.api.dto;

import java.time.Instant;
import java.util.List;

/** The minimums of a job (empty if never set). */
public record QualificationRequirementResponse(
    String minEducationLevel,
    Integer minYearsExperience,
    List<String> mandatorySkillCodes,
    Instant updatedAt) {}
