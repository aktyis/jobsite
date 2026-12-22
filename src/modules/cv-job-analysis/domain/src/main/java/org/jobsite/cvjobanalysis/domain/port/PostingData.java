package org.jobsite.cvjobanalysis.domain.port;

import java.util.List;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.ExperienceRange;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.Location;
import org.jobsite.buildingblocks.sharedkernel.OccupationCode;
import org.jobsite.buildingblocks.sharedkernel.SalaryRange;
import org.jobsite.buildingblocks.sharedkernel.WorkArrangement;
import org.jobsite.cvjobanalysis.domain.model.LanguageProficiency;

/** A job posting as BC-09 reads it from BC-07. */
public record PostingData(
    JobPostingId id,
    EmployerId employerId,
    PostingSource source,
    String title,
    Language titleLanguage,
    String summary,
    Language summaryLanguage,
    OccupationCode occupation,
    List<StructuredSkill> requiredSkills,
    String educationLevelCode,
    ExperienceRange experience,
    WorkArrangement arrangement,
    Location location,
    SalaryRange salary,
    List<LanguageProficiency> languages,
    String genderRequirement) {}
