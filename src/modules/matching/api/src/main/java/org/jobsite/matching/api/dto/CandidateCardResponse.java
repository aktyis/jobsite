package org.jobsite.matching.api.dto;

import java.util.List;
import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.Location;
import org.jobsite.buildingblocks.sharedkernel.SalaryRange;

/** A candidate as an employer sees it in the ranking: no name, no contact (INV-BC11-31). */
public record CandidateCardResponse(
    UUID jobSeekerId,
    Integer matchPercentage,
    String fit,
    List<InsightItemResponse> strengths,
    List<InsightItemResponse> gaps,
    List<String> skillCodes,
    String educationLevelCode,
    Integer totalExperienceYears,
    List<Location> locations,
    SalaryRange salaryExpectation,
    String availability) {}
