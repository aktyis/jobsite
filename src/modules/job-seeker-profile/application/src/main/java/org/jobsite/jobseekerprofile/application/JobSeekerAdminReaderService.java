package org.jobsite.jobseekerprofile.application;

import java.util.Optional;
import org.jobsite.buildingblocks.application.QueryBus;
import org.jobsite.buildingblocks.contracts.Page;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.jobseekerprofile.application.query.FindJobSeekerAccountQuery;
import org.jobsite.jobseekerprofile.application.query.SearchJobSeekerAccountsQuery;
import org.jobsite.jobseekerprofile.contracts.api.JobSeekerAccountSummary;
import org.jobsite.jobseekerprofile.contracts.api.JobSeekerAdminReader;
import org.jobsite.jobseekerprofile.domain.model.AccountStatus;

/** {@link JobSeekerAdminReader} over the query bus. */
final class JobSeekerAdminReaderService implements JobSeekerAdminReader {

  private final QueryBus queries;

  JobSeekerAdminReaderService(QueryBus queries) {
    this.queries = queries;
  }

  @Override
  public Optional<JobSeekerAccountSummary> findAccount(JobSeekerId jobSeekerId) {
    return SeekerProfileReaderService.orThrow(
        queries.ask(new FindJobSeekerAccountQuery(jobSeekerId)));
  }

  @Override
  public Page<JobSeekerAccountSummary> search(String accountStatus, int page, int size) {
    if (page < 0 || size < 1 || size > 100) {
      throw new IllegalArgumentException("page must be >= 0 and size 1 to 100");
    }
    AccountStatus status = accountStatus == null ? null : AccountStatus.valueOf(accountStatus);
    return SeekerProfileReaderService.orThrow(
        queries.ask(new SearchJobSeekerAccountsQuery(status, page, size)));
  }
}
