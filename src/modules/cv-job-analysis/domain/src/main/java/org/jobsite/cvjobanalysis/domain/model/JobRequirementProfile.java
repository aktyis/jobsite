package org.jobsite.cvjobanalysis.domain.model;

import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.domain.ValueObject;
import org.jobsite.buildingblocks.sharedkernel.EducationLevel;
import org.jobsite.buildingblocks.sharedkernel.ExperienceRange;
import org.jobsite.buildingblocks.sharedkernel.Location;
import org.jobsite.buildingblocks.sharedkernel.OccupationCode;
import org.jobsite.buildingblocks.sharedkernel.SalaryRange;
import org.jobsite.buildingblocks.sharedkernel.TrainingProgramCode;
import org.jobsite.buildingblocks.sharedkernel.WorkArrangement;

/** The matching-ready summary of one job posting (structured form plus description analysis). */
public record JobRequirementProfile(
    OccupationCode occupation,
    Set<WeightedSkill> requiredSkills,
    EducationLevel educationLevel,
    Set<TrainingProgramCode> trainingPrograms,
    ExperienceRange experienceRange,
    Location location,
    WorkArrangement workArrangement,
    SalaryRange salaryRange,
    Set<LanguageProficiency> languages,
    GenderRequirement genderRequirement)
    implements ValueObject {

  public JobRequirementProfile {
    Objects.requireNonNull(requiredSkills, "requiredSkills");
    Objects.requireNonNull(trainingPrograms, "trainingPrograms");
    Objects.requireNonNull(workArrangement, "workArrangement");
    Objects.requireNonNull(languages, "languages");
    Error violation = SkillSets.violation(requiredSkills, false);
    if (violation != null) {
      throw new IllegalArgumentException(violation.code());
    }
    requiredSkills = java.util.Collections.unmodifiableSet(new LinkedHashSet<>(requiredSkills));
    trainingPrograms = java.util.Collections.unmodifiableSet(new LinkedHashSet<>(trainingPrograms));
    languages = java.util.Collections.unmodifiableSet(new LinkedHashSet<>(languages));
  }

  /** Validating factory: INV-BC09-16 violations are failures. */
  public static Result<JobRequirementProfile> of(
      OccupationCode occupation,
      Set<WeightedSkill> requiredSkills,
      EducationLevel educationLevel,
      Set<TrainingProgramCode> trainingPrograms,
      ExperienceRange experienceRange,
      Location location,
      WorkArrangement workArrangement,
      SalaryRange salaryRange,
      Set<LanguageProficiency> languages,
      GenderRequirement genderRequirement) {
    Error violation = SkillSets.violation(requiredSkills, false);
    if (violation != null) {
      return Result.failure(violation);
    }
    return Result.success(
        new JobRequirementProfile(
            occupation,
            requiredSkills,
            educationLevel,
            trainingPrograms,
            experienceRange,
            location,
            workArrangement,
            salaryRange,
            languages,
            genderRequirement));
  }
}
