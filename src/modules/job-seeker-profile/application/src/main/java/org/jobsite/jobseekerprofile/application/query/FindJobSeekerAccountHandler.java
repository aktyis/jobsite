package org.jobsite.jobseekerprofile.application.query;

import java.util.Optional;
import org.jobsite.buildingblocks.application.QueryHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.jobseekerprofile.contracts.api.JobSeekerAccountSummary;
import org.jobsite.jobseekerprofile.domain.repository.JobSeekerRepository;

/** Handles {@link FindJobSeekerAccountQuery}. */
public final class FindJobSeekerAccountHandler
    implements QueryHandler<FindJobSeekerAccountQuery, Optional<JobSeekerAccountSummary>> {

  private final JobSeekerRepository seekers;

  public FindJobSeekerAccountHandler(JobSeekerRepository seekers) {
    this.seekers = seekers;
  }

  @Override
  public Class<FindJobSeekerAccountQuery> queryType() {
    return FindJobSeekerAccountQuery.class;
  }

  @Override
  public Result<Optional<JobSeekerAccountSummary>> handle(FindJobSeekerAccountQuery q) {
    return Result.success(seekers.findById(q.jobSeekerId()).map(ProfileViews::summary));
  }
}
