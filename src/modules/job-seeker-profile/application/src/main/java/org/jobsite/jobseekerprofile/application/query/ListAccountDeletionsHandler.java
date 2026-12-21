package org.jobsite.jobseekerprofile.application.query;

import java.util.List;
import org.jobsite.buildingblocks.application.QueryHandler;
import org.jobsite.buildingblocks.contracts.Page;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.Role;
import org.jobsite.jobseekerprofile.domain.model.deletion.AccountDeletionTimeoutPolicy;
import org.jobsite.jobseekerprofile.domain.repository.AccountDeletionRepository;

/** Handles {@link ListAccountDeletionsQuery}. */
public final class ListAccountDeletionsHandler
    implements QueryHandler<ListAccountDeletionsQuery, Page<AccountDeletionAdminDto>> {

  private final AccountDeletionRepository deletions;
  private final AccountDeletionTimeoutPolicy policy;

  public ListAccountDeletionsHandler(
      AccountDeletionRepository deletions, AccountDeletionTimeoutPolicy policy) {
    this.deletions = deletions;
    this.policy = policy;
  }

  @Override
  public Class<ListAccountDeletionsQuery> queryType() {
    return ListAccountDeletionsQuery.class;
  }

  @Override
  public Result<Page<AccountDeletionAdminDto>> handle(ListAccountDeletionsQuery q) {
    Actor a = q.requester() == null ? Actor.guest() : q.requester();
    if (!a.hasRole(Role.ADMIN)) {
      return Result.failure(AccessErrors.forbidden());
    }
    if (!a.mfaVerified()) {
      return Result.failure(AccessErrors.mfaRequired());
    }
    if (!AccessErrors.validPaging(q.page(), q.size())) {
      return Result.failure(AccessErrors.invalidPaging());
    }
    List<AccountDeletionAdminDto> items =
        deletions.search(q.state(), q.page(), q.size()).stream()
            .map(d ->
                new AccountDeletionAdminDto(
                    d.jobSeekerId(),
                    d.state(),
                    d.requestedAt(),
                    d.deadlineAt(),
                    d.legalDeadlineAt(policy),
                    ProfileViews.contexts(d.acknowledgedContexts()),
                    ProfileViews.contexts(d.missingContexts()),
                    d.retryCount(),
                    d.lastRetryAt(),
                    d.escalatedAt()))
            .toList();
    return Result.success(new Page<>(items, q.page(), q.size(), deletions.count(q.state())));
  }
}
