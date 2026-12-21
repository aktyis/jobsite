package org.jobsite.jobseekerprofile.application.query;

import org.jobsite.buildingblocks.application.QueryHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.jobseekerprofile.domain.model.JobSeekerProfileErrors;
import org.jobsite.jobseekerprofile.domain.repository.JobSeekerRepository;

/** Handles {@link GetMyProfileQuery}. */
public final class GetMyProfileHandler implements QueryHandler<GetMyProfileQuery, MyProfileDto> {

  private final JobSeekerRepository seekers;

  public GetMyProfileHandler(JobSeekerRepository seekers) {
    this.seekers = seekers;
  }

  @Override
  public Class<GetMyProfileQuery> queryType() {
    return GetMyProfileQuery.class;
  }

  @Override
  public Result<MyProfileDto> handle(GetMyProfileQuery q) {
    return seekers
        .findById(q.jobSeekerId())
        .map(s -> Result.success(ProfileViews.mine(s)))
        .orElseGet(() -> Result.failure(JobSeekerProfileErrors.notFound()));
  }
}
