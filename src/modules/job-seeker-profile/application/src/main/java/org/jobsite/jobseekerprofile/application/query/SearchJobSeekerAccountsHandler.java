package org.jobsite.jobseekerprofile.application.query;

import org.jobsite.buildingblocks.application.QueryHandler;
import org.jobsite.buildingblocks.contracts.Page;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.jobseekerprofile.contracts.api.JobSeekerAccountSummary;
import org.jobsite.jobseekerprofile.domain.repository.JobSeekerRepository;

/** Handles {@link SearchJobSeekerAccountsQuery}. */
public final class SearchJobSeekerAccountsHandler
    implements QueryHandler<SearchJobSeekerAccountsQuery, Page<JobSeekerAccountSummary>> {

  private final JobSeekerRepository seekers;

  public SearchJobSeekerAccountsHandler(JobSeekerRepository seekers) {
    this.seekers = seekers;
  }

  @Override
  public Class<SearchJobSeekerAccountsQuery> queryType() {
    return SearchJobSeekerAccountsQuery.class;
  }

  @Override
  public Result<Page<JobSeekerAccountSummary>> handle(SearchJobSeekerAccountsQuery q) {
    if (!AccessErrors.validPaging(q.page(), q.size())) {
      return Result.failure(AccessErrors.invalidPaging());
    }
    return Result.success(
        new Page<>(
            seekers.search(q.accountStatus(), q.page(), q.size()).stream()
                .map(ProfileViews::summary)
                .toList(),
            q.page(),
            q.size(),
            seekers.count(q.accountStatus())));
  }
}
