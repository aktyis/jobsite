package org.jobsite.identityaccess.application.query;

import java.util.Objects;
import java.util.Optional;
import org.jobsite.buildingblocks.application.QueryHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.identityaccess.contracts.api.ContactDetails;
import org.jobsite.identityaccess.domain.model.AccountStatus;
import org.jobsite.identityaccess.domain.repository.UserAccountRepository;

/** {@link FindContact}: data for every status but PURGED (AC-BC01-31). */
public final class FindContactHandler
    implements QueryHandler<FindContact, Optional<ContactDetails>> {

  private final UserAccountRepository accounts;

  public FindContactHandler(UserAccountRepository accounts) {
    this.accounts = Objects.requireNonNull(accounts, "accounts");
  }

  @Override
  public Class<FindContact> queryType() {
    return FindContact.class;
  }

  @Override
  public Result<Optional<ContactDetails>> handle(FindContact query) {
    return Result.success(
        accounts
            .findById(query.userAccountId())
            .filter(a -> a.status() != AccountStatus.PURGED)
            .map(a ->
                new ContactDetails(
                    a.id(),
                    a.email() == null ? null : a.email().value(),
                    a.emailVerified(),
                    a.mobile() == null ? null : a.mobile().value(),
                    a.mobileVerified(),
                    a.preferredLanguage())));
  }
}
