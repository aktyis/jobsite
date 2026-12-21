package org.jobsite.jobseekerprofile.application.query;

import org.jobsite.buildingblocks.application.QueryHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.jobseekerprofile.domain.model.JobSeeker;
import org.jobsite.jobseekerprofile.domain.model.JobSeekerProfileErrors;
import org.jobsite.jobseekerprofile.domain.repository.JobSeekerRepository;

/** Handles {@link GetPublicProfileQuery}. */
public final class GetPublicProfileHandler
    implements QueryHandler<GetPublicProfileQuery, PublicProfileDto> {

  private final JobSeekerRepository seekers;

  public GetPublicProfileHandler(JobSeekerRepository seekers) {
    this.seekers = seekers;
  }

  @Override
  public Class<GetPublicProfileQuery> queryType() {
    return GetPublicProfileQuery.class;
  }

  @Override
  public Result<PublicProfileDto> handle(GetPublicProfileQuery q) {
    if (q.token() == null || q.token().isBlank()) {
      return Result.failure(JobSeekerProfileErrors.publicLinkNotFound());
    }
    return seekers
        .findByPublicLinkToken(q.token())
        .filter(JobSeeker::publicPageVisible)
        .map(s -> Result.success(ProfileViews.publicView(s)))
        .orElseGet(() -> Result.failure(JobSeekerProfileErrors.publicLinkNotFound()));
  }
}
