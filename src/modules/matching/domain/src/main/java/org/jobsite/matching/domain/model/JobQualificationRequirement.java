package org.jobsite.matching.domain.model;

import java.time.Instant;
import java.util.Set;
import org.jobsite.buildingblocks.domain.AggregateRoot;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.EducationLevel;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.SkillCode;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.matching.domain.event.QualificationRequirementChanged;

/** Per-job minimums set by the owning employer (package 5.5). Applies to that job only. */
public final class JobQualificationRequirement extends AggregateRoot<JobPostingId> {

  public static final int MAX_YEARS = 60;
  public static final int MAX_SKILLS = 30;

  private final EmployerId employerId;
  private EducationLevel minEducationLevel;
  private Integer minYearsExperience;
  private Set<SkillCode> mandatorySkills;
  private Instant updatedAt;
  private UserAccountId updatedBy;

  private JobQualificationRequirement(
      JobPostingId id,
      EmployerId employerId,
      EducationLevel minEducationLevel,
      Integer minYearsExperience,
      Set<SkillCode> mandatorySkills,
      Instant updatedAt,
      UserAccountId updatedBy,
      long version) {
    super(id, version);
    this.employerId = employerId;
    this.minEducationLevel = minEducationLevel;
    this.minYearsExperience = minYearsExperience;
    this.mandatorySkills = Set.copyOf(mandatorySkills);
    this.updatedAt = updatedAt;
    this.updatedBy = updatedBy;
  }

  /** A requirement that has never been set (no filter), not yet stored. */
  public static JobQualificationRequirement none(JobPostingId job, EmployerId employer) {
    return new JobQualificationRequirement(job, employer, null, null, Set.of(), null, null, 0L);
  }

  public static JobQualificationRequirement restore(
      JobPostingId job,
      EmployerId employer,
      EducationLevel minEducation,
      Integer minYears,
      Set<SkillCode> skills,
      Instant updatedAt,
      UserAccountId updatedBy,
      long version) {
    return new JobQualificationRequirement(
        job, employer, minEducation, minYears, skills, updatedAt, updatedBy, version);
  }

  /**
   * Replaces the minimums. {@code activeCodes} are the mandatory skills that the taxonomy reports
   * as ACTIVE (INV-BC11-25).
   */
  public Result<Void> replace(
      EducationLevel minEducation,
      Integer minYears,
      Set<SkillCode> skills,
      Set<SkillCode> activeCodes,
      UserAccountId by,
      Instant now) {
    if (minYears != null && (minYears < 0 || minYears > MAX_YEARS)) {
      return Result.failure(
          MatchingErrors.invalidQualification("minimum years must be 0 to " + MAX_YEARS));
    }
    if (skills.size() > MAX_SKILLS) {
      return Result.failure(
          MatchingErrors.invalidQualification("at most " + MAX_SKILLS + " mandatory skills"));
    }
    if (!activeCodes.containsAll(skills)) {
      return Result.failure(MatchingErrors.inactiveSkillCode());
    }
    this.minEducationLevel = minEducation;
    this.minYearsExperience = minYears;
    this.mandatorySkills = Set.copyOf(skills);
    this.updatedAt = now;
    this.updatedBy = by;
    raise(new QualificationRequirementChanged(id(), now));
    return Result.success();
  }

  public boolean isSatisfiedBy(SeekerMatchingProfile profile) {
    return QualificationRequirementSpec.isSatisfiedBy(this, profile);
  }

  public boolean isEmpty() {
    return minEducationLevel == null && minYearsExperience == null && mandatorySkills.isEmpty();
  }

  public EmployerId employerId() {
    return employerId;
  }

  public EducationLevel minEducationLevel() {
    return minEducationLevel;
  }

  public Integer minYearsExperience() {
    return minYearsExperience;
  }

  public Set<SkillCode> mandatorySkills() {
    return mandatorySkills;
  }

  public Instant updatedAt() {
    return updatedAt;
  }

  public UserAccountId updatedBy() {
    return updatedBy;
  }
}
