package org.jobsite.jobseekerprofile.application.query;

import org.jobsite.buildingblocks.application.QueryHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.Role;
import org.jobsite.jobseekerprofile.domain.model.JobSeeker;
import org.jobsite.jobseekerprofile.domain.model.JobSeekerProfileErrors;
import org.jobsite.jobseekerprofile.domain.repository.JobSeekerRepository;

/** Handles {@link GetCandidateProfileQuery}. */
public final class GetCandidateProfileHandler
    implements QueryHandler<GetCandidateProfileQuery, EmployerFacingProfileDto> {

  private final JobSeekerRepository seekers;

  public GetCandidateProfileHandler(JobSeekerRepository seekers) {
    this.seekers = seekers;
  }

  @Override
  public Class<GetCandidateProfileQuery> queryType() {
    return GetCandidateProfileQuery.class;
  }

  @Override
  public Result<EmployerFacingProfileDto> handle(GetCandidateProfileQuery q) {
    Actor a = q.requester() == null ? Actor.guest() : q.requester();
    if (!a.hasAnyRole(Role.EMPLOYER_OWNER, Role.EMPLOYER_RECRUITER, Role.ADMIN)) {
      return Result.failure(AccessErrors.forbidden());
    }
    return seekers
        .findById(q.jobSeekerId())
        .filter(JobSeeker::visibleToEmployers)
        .map(s -> Result.success(ProfileViews.employerView(s)))
        .orElseGet(() -> Result.failure(JobSeekerProfileErrors.profileNotVisible()));
  }
}
