package org.jobsite.notification.infrastructure.adapter;

import java.util.Objects;
import java.util.Optional;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.identityaccess.contracts.api.ContactDetails;
import org.jobsite.identityaccess.contracts.api.ContactLookup;
import org.jobsite.notification.domain.model.NotificationErrors;
import org.jobsite.notification.domain.model.RecipientContact;
import org.jobsite.notification.domain.port.ContactLookupPort;
import org.springframework.beans.factory.ObjectProvider;

/**
 * BC-01 {@code ContactLookup} as the {@link ContactLookupPort}. The provider answers an Optional;
 * an exception of the provider is an outage (code-only log, never the address). The upstream bean
 * is resolved at call time.
 */
public final class ContactLookupAdapter implements ContactLookupPort {

  private static final System.Logger LOG = System.getLogger(ContactLookupAdapter.class.getName());

  private final ObjectProvider<ContactLookup> upstream;

  public ContactLookupAdapter(ObjectProvider<ContactLookup> upstream) {
    this.upstream = Objects.requireNonNull(upstream, "upstream");
  }

  @Override
  public Result<Optional<RecipientContact>> find(UserAccountId id) {
    try {
      Optional<ContactDetails> found = upstream.getObject().findContact(id);
      return Result.success(found.map(ContactLookupAdapter::map));
    } catch (RuntimeException e) {
      LOG.log(
          System.Logger.Level.WARNING,
          "contact lookup failed: userAccountId="
              + id.value()
              + " error="
              + e.getClass().getSimpleName());
      return Result.failure(NotificationErrors.lookupUnavailable());
    }
  }

  private static RecipientContact map(ContactDetails c) {
    return new RecipientContact(
        c.userAccountId(),
        c.email(),
        c.emailVerified(),
        c.mobile(),
        c.mobileVerified(),
        c.preferredLanguage());
  }
}
