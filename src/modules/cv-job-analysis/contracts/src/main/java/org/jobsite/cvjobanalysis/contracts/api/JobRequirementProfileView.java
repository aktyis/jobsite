package org.jobsite.cvjobanalysis.contracts.api;

import java.util.List;
import org.jobsite.buildingblocks.sharedkernel.EducationLevel;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.ExperienceRange;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.Location;
import org.jobsite.buildingblocks.sharedkernel.SalaryRange;
import org.jobsite.buildingblocks.sharedkernel.TaxonomyVersion;
import org.jobsite.buildingblocks.sharedkernel.WorkArrangement;

/**
 * The job requirement profile (Tactical §4.1).
 *
 * @param jobPostingId the posting
 * @param employerId nullable: partner job
 * @param profileVersion profile version, starting at 1
 * @param taxonomyVersion taxonomy version the profile was built from
 * @param occupationCode {@code OccupationCode} value, nullable
 * @param requiredSkills skills (REQUIRED / PREFERRED)
 * @param educationLevel nullable
 * @param trainingProgramCodes always empty in Phase 1 (G-XQ-28)
 * @param experienceRange nullable
 * @param location nullable (ONLINE)
 * @param workArrangement required
 * @param salaryRange nullable
 * @param languages language requirements
 * @param genderRequirement nullable: MALE or FEMALE; display only, never a scoring input (G-HQ-05)
 * @param inferredFields OCCUPATION and/or EXPERIENCE_RANGE filled from the description (G-XQ-39)
 */
public record JobRequirementProfileView(
    JobPostingId jobPostingId,
    EmployerId employerId,
    int profileVersion,
    TaxonomyVersion taxonomyVersion,
    String occupationCode,
    List<WeightedSkillView> requiredSkills,
    EducationLevel educationLevel,
    List<String> trainingProgramCodes,
    ExperienceRange experienceRange,
    Location location,
    WorkArrangement workArrangement,
    SalaryRange salaryRange,
    List<LanguageProficiencyView> languages,
    String genderRequirement,
    List<String> inferredFields) {}
