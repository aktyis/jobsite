package org.jobsite.matching.api.dto;

import java.util.List;
import java.util.UUID;

/** Criteria of a candidate search; {@code availability} is not supported in Phase 1. */
public record CandidateSearchRequest(
    List<String> skillCodes,
    String minEducationLevel,
    List<String> trainingProgramCodes,
    Integer minYearsExperience,
    List<String> governorateCodes,
    String availability,
    UUID forJobPostingId) {}
