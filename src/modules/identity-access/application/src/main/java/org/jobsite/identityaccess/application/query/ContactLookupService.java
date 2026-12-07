package org.jobsite.identityaccess.application.query;

import java.util.Objects;
import java.util.Optional;
import org.jobsite.buildingblocks.application.QueryBus;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.identityaccess.contracts.api.ContactDetails;
import org.jobsite.identityaccess.contracts.api.ContactLookup;

/** {@link ContactLookup} over the query bus (K-47 provider rule). */
public final class ContactLookupService implements ContactLookup {

  private final QueryBus queries;

  public ContactLookupService(QueryBus queries) {
    this.queries = Objects.requireNonNull(queries, "queries");
  }

  @Override
  public Optional<ContactDetails> findContact(UserAccountId userAccountId) {
    if (userAccountId == null) {
      return Optional.empty();
    }
    Result<Optional<ContactDetails>> result = queries.ask(new FindContact(userAccountId));
    return result.isSuccess() ? result.value() : Optional.empty();
  }
}
