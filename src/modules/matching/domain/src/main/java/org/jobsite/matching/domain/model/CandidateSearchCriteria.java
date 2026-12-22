package org.jobsite.matching.domain.model;

import java.util.Set;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.domain.ValueObject;
import org.jobsite.buildingblocks.sharedkernel.EducationLevel;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.SkillCode;
import org.jobsite.buildingblocks.sharedkernel.TrainingProgramCode;

/** What an employer searches for (FR-93). At least one filter; availability is not supported. */
public record CandidateSearchCriteria(
    Set<SkillCode> skills,
    EducationLevel minEducation,
    Set<TrainingProgramCode> trainingPrograms,
    Integer minYearsExperience,
    Set<String> governorateCodes,
    String availability,
    JobPostingId forJob)
    implements ValueObject {

  public static final int MAX_SKILLS = 20;

  public CandidateSearchCriteria {
    skills = skills == null ? Set.of() : Set.copyOf(skills);
    trainingPrograms = trainingPrograms == null ? Set.of() : Set.copyOf(trainingPrograms);
    governorateCodes = governorateCodes == null ? Set.of() : Set.copyOf(governorateCodes);
  }

  /** Validates: availability first, then "at least one filter", then limits. */
  public static Result<CandidateSearchCriteria> validated(CandidateSearchCriteria c) {
    if (c.availability() != null) {
      return Result.failure(MatchingErrors.availabilityNotSupported());
    }
    boolean anyFilter =
        !c.skills().isEmpty()
            || c.minEducation() != null
            || !c.trainingPrograms().isEmpty()
            || c.minYearsExperience() != null
            || !c.governorateCodes().isEmpty();
    if (!anyFilter) {
      return Result.failure(
          MatchingErrors.invalidSearchCriteria("at least one filter is required"));
    }
    if (c.skills().size() > MAX_SKILLS) {
      return Result.failure(
          MatchingErrors.invalidSearchCriteria("at most " + MAX_SKILLS + " skills"));
    }
    if (c.minYearsExperience() != null && c.minYearsExperience() < 0) {
      return Result.failure(
          MatchingErrors.invalidSearchCriteria("minimum years must not be negative"));
    }
    return Result.success(c);
  }
}
