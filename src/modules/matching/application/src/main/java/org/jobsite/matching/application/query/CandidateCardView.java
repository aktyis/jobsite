package org.jobsite.matching.application.query;

import java.util.List;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.Location;
import org.jobsite.buildingblocks.sharedkernel.SalaryRange;
import org.jobsite.matching.domain.model.InsightItem;
import org.jobsite.matching.domain.model.OverallFit;

/** An employer-facing candidate: no name and no contact (INV-BC11-31). */
public record CandidateCardView(
    JobSeekerId jobSeekerId,
    Integer matchPercentage,
    OverallFit fit,
    List<InsightItem> strengths,
    List<InsightItem> gaps,
    List<String> skillCodes,
    String educationLevelCode,
    Integer totalExperienceYears,
    List<Location> locations,
    SalaryRange salaryExpectation,
    String availability) {}
