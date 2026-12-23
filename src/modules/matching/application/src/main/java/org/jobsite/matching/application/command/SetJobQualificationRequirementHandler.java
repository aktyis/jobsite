package org.jobsite.matching.application.command;

import java.time.Instant;
import java.util.HashSet;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.EducationLevel;
import org.jobsite.buildingblocks.sharedkernel.SkillCode;
import org.jobsite.matching.domain.model.JobMatchingView;
import org.jobsite.matching.domain.model.JobQualificationRequirement;
import org.jobsite.matching.domain.model.MatchingErrors;
import org.jobsite.matching.domain.model.TaskType;
import org.jobsite.matching.domain.port.EmployerMembership;

/**
 * Replaces the qualification requirement of a job (INV-BC11-23..25); queues a shortlist refresh.
 */
public final class SetJobQualificationRequirementHandler
    implements CommandHandler<SetJobQualificationRequirement, Void> {

  private final CommandDependencies d;
  private final EmployerAccess access;

  public SetJobQualificationRequirementHandler(CommandDependencies deps) {
    this.d = Objects.requireNonNull(deps, "deps");
    this.access = new EmployerAccess(d.memberships(), d.jobViews());
  }

  @Override
  public Class<SetJobQualificationRequirement> commandType() {
    return SetJobQualificationRequirement.class;
  }

  @Override
  public Result<Void> handle(SetJobQualificationRequirement c) {
    Result<EmployerMembership> member = access.member(c.actor());
    if (!member.isSuccess()) {
      return Result.failure(member.error());
    }
    Result<JobMatchingView> job = access.ownedJob(member.value(), c.job(), false);
    if (!job.isSuccess()) {
      return Result.failure(job.error());
    }
    EducationLevel education = null;
    if (c.minEducationLevelCode() != null) {
      Result<Optional<EducationLevel>> level =
          d.taxonomy().educationLevel(c.minEducationLevelCode());
      if (!level.isSuccess()) {
        return Result.failure(level.error());
      }
      if (level.value().isEmpty()) {
        return Result.failure(MatchingErrors.invalidQualification("unknown education level code"));
      }
      education = level.value().get();
    }
    Set<SkillCode> skills = new HashSet<>();
    for (String code :
        c.mandatorySkillCodes() == null ? Set.<String>of() : c.mandatorySkillCodes()) {
      Result<SkillCode> parsed = SkillCode.of(code);
      if (!parsed.isSuccess()) {
        return Result.failure(MatchingErrors.invalidQualification("invalid skill code"));
      }
      skills.add(parsed.value());
    }
    Set<SkillCode> active = Set.of();
    if (!skills.isEmpty() && skills.size() <= JobQualificationRequirement.MAX_SKILLS) {
      Result<Set<SkillCode>> checked = d.taxonomy().activeSkillCodes(skills);
      if (!checked.isSuccess()) {
        return Result.failure(checked.error());
      }
      active = checked.value();
    }
    Instant now = d.clock().instant();
    JobQualificationRequirement requirement =
        d.qualifications()
            .findById(c.job())
            .orElseGet(
                () -> JobQualificationRequirement.none(c.job(), member.value().employerId()));
    Result<Void> replaced =
        requirement.replace(
            education, c.minYearsExperience(), skills, active, c.actor().userAccountId(), now);
    if (!replaced.isSuccess()) {
      return replaced;
    }
    d.qualifications().save(requirement);
    requirement.pullDomainEvents();
    d.tasks().enqueue(TaskType.SHORTLIST, c.job().value(), now);
    return Result.success();
  }
}
