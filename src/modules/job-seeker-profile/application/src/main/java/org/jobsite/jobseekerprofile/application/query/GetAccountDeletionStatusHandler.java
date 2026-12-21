package org.jobsite.jobseekerprofile.application.query;

import org.jobsite.buildingblocks.application.QueryHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.jobseekerprofile.domain.model.JobSeekerProfileErrors;
import org.jobsite.jobseekerprofile.domain.repository.AccountDeletionRepository;

/** Handles {@link GetAccountDeletionStatusQuery}. */
public final class GetAccountDeletionStatusHandler
    implements QueryHandler<GetAccountDeletionStatusQuery, AccountDeletionStatusDto> {

  private final AccountDeletionRepository deletions;

  public GetAccountDeletionStatusHandler(AccountDeletionRepository deletions) {
    this.deletions = deletions;
  }

  @Override
  public Class<GetAccountDeletionStatusQuery> queryType() {
    return GetAccountDeletionStatusQuery.class;
  }

  @Override
  public Result<AccountDeletionStatusDto> handle(GetAccountDeletionStatusQuery q) {
    return deletions
        .findById(q.jobSeekerId())
        .map(d ->
            Result.success(
                new AccountDeletionStatusDto(
                    d.state(),
                    ProfileViews.contexts(d.acknowledgedContexts()),
                    d.requestedAt(),
                    d.completedAt())))
        .orElseGet(() -> Result.failure(JobSeekerProfileErrors.deletionNotFound()));
  }
}
