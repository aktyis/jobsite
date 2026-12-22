package org.jobsite.cvjobanalysis.domain.model;

import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.domain.ValueObject;
import org.jobsite.buildingblocks.sharedkernel.EducationLevel;
import org.jobsite.buildingblocks.sharedkernel.Location;
import org.jobsite.buildingblocks.sharedkernel.SalaryRange;
import org.jobsite.buildingblocks.sharedkernel.TrainingProgramCode;
import org.jobsite.buildingblocks.sharedkernel.WorkArrangement;

/**
 * The matching-ready summary of one seeker, built from confirmed data only. There is no gender, no
 * name and no contact component (INV-BC09-12). Unknown data is null, never 0.
 */
public record SeekerMatchingProfile(
    Set<WeightedSkill> normalizedSkills,
    EducationLevel educationLevel,
    Set<TrainingProgramCode> trainingPrograms,
    ExperienceSummary experience,
    Set<Location> locations,
    SalaryRange salaryExpectation,
    Set<WorkArrangement> workArrangements,
    Set<LanguageProficiency> languages)
    implements ValueObject {

  public SeekerMatchingProfile {
    Objects.requireNonNull(normalizedSkills, "normalizedSkills");
    Objects.requireNonNull(trainingPrograms, "trainingPrograms");
    Objects.requireNonNull(locations, "locations");
    Objects.requireNonNull(workArrangements, "workArrangements");
    Objects.requireNonNull(languages, "languages");
    Error violation = SkillSets.violation(normalizedSkills, true);
    if (violation != null) {
      throw new IllegalArgumentException(violation.code());
    }
    normalizedSkills = copy(normalizedSkills);
    trainingPrograms = copy(trainingPrograms);
    locations = copy(locations);
    workArrangements = copy(workArrangements);
    languages = copy(languages);
  }

  private static <T> Set<T> copy(Set<T> in) {
    return java.util.Collections.unmodifiableSet(new LinkedHashSet<>(in));
  }

  /** Validating factory: INV-BC09-16 violations are failures. */
  public static Result<SeekerMatchingProfile> of(
      Set<WeightedSkill> normalizedSkills,
      EducationLevel educationLevel,
      Set<TrainingProgramCode> trainingPrograms,
      ExperienceSummary experience,
      Set<Location> locations,
      SalaryRange salaryExpectation,
      Set<WorkArrangement> workArrangements,
      Set<LanguageProficiency> languages) {
    Error violation = SkillSets.violation(normalizedSkills, true);
    if (violation != null) {
      return Result.failure(violation);
    }
    return Result.success(
        new SeekerMatchingProfile(
            normalizedSkills,
            educationLevel,
            trainingPrograms,
            experience,
            locations,
            salaryExpectation,
            workArrangements,
            languages));
  }
}
