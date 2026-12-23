package org.jobsite.matching.api.dto;

import java.util.List;

/** The minimums an employer sets for a job. */
public record QualificationRequirementRequest(
    String minEducationLevel, Integer minYearsExperience, List<String> mandatorySkillCodes) {}
