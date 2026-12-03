package org.jobsite.cvjobanalysis.contracts.api;

import java.util.List;
import java.util.Map;
import org.jobsite.buildingblocks.sharedkernel.EducationLevel;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.Location;
import org.jobsite.buildingblocks.sharedkernel.SalaryRange;
import org.jobsite.buildingblocks.sharedkernel.TaxonomyVersion;
import org.jobsite.buildingblocks.sharedkernel.WorkArrangement;

/**
 * The seeker matching profile (Tactical §4.1). No gender, no name or contact data (INV-BC09-12).
 *
 * @param jobSeekerId the seeker
 * @param profileVersion profile version, starting at 1
 * @param taxonomyVersion taxonomy version the profile was built from
 * @param skills normalized skills (PRIMARY / SECONDARY)
 * @param educationLevel highest education level; {@code null} = unknown
 * @param trainingProgramCodes {@code TrainingProgramCode} values
 * @param totalExperienceYears {@code null} = unknown, never 0 for "no data" (G-XQ-29)
 * @param experienceYearsByOccupation years per {@code OccupationCode} value
 * @param locations current and preferred locations
 * @param salaryExpectation nullable
 * @param workArrangements preferred work arrangements
 * @param languages always empty in Phase 1 (G-XQ-28)
 */
public record SeekerMatchingProfileView(
    JobSeekerId jobSeekerId,
    int profileVersion,
    TaxonomyVersion taxonomyVersion,
    List<WeightedSkillView> skills,
    EducationLevel educationLevel,
    List<String> trainingProgramCodes,
    Integer totalExperienceYears,
    Map<String, Integer> experienceYearsByOccupation,
    List<Location> locations,
    SalaryRange salaryExpectation,
    List<WorkArrangement> workArrangements,
    List<LanguageProficiencyView> languages) {}
