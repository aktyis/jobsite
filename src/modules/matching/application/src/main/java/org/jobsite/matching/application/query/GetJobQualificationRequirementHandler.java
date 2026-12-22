package org.jobsite.matching.application.query;

import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.jobsite.buildingblocks.application.QueryHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.SkillCode;
import org.jobsite.matching.domain.model.JobMatchingView;
import org.jobsite.matching.domain.model.JobQualificationRequirement;
import org.jobsite.matching.domain.port.EmployerMembership;

/** The qualification requirement of a job (empty when none was set). */
public final class GetJobQualificationRequirementHandler
    implements QueryHandler<GetJobQualificationRequirement, QualificationRequirementView> {

  private final QueryDependencies d;
  private final QueryAccess access;

  public GetJobQualificationRequirementHandler(QueryDependencies deps) {
    this.d = Objects.requireNonNull(deps, "deps");
    this.access = new QueryAccess(deps);
  }

  @Override
  public Class<GetJobQualificationRequirement> queryType() {
    return GetJobQualificationRequirement.class;
  }

  @Override
  public Result<QualificationRequirementView> handle(GetJobQualificationRequirement q) {
    Result<EmployerMembership> member = access.member(q.actor());
    if (!member.isSuccess()) {
      return Result.failure(member.error());
    }
    Result<JobMatchingView> job = access.ownedJob(member.value(), q.job());
    if (!job.isSuccess()) {
      return Result.failure(job.error());
    }
    Optional<JobQualificationRequirement> found = d.qualifications().findById(q.job());
    if (found.isEmpty()) {
      return Result.success(new QualificationRequirementView(null, null, Set.of(), null));
    }
    JobQualificationRequirement r = found.get();
    return Result.success(
        new QualificationRequirementView(
            r.minEducationLevel() == null ? null : r.minEducationLevel().code(),
            r.minYearsExperience(),
            r.mandatorySkills().stream().map(SkillCode::value).collect(Collectors.toSet()),
            r.updatedAt()));
  }
}
