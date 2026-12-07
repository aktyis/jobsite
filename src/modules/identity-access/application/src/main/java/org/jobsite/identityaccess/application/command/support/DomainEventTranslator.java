package org.jobsite.identityaccess.application.command.support;

import org.jobsite.buildingblocks.application.EventPublisher;
import org.jobsite.buildingblocks.domain.DomainEvent;
import org.jobsite.identityaccess.contracts.events.AccountLocked;
import org.jobsite.identityaccess.contracts.events.UserAccountActivated;
import org.jobsite.identityaccess.domain.event.AccountActivated;
import org.jobsite.identityaccess.domain.event.AccountLockedOut;
import org.jobsite.identityaccess.domain.model.UserAccount;

/** Publishes the integration events of an account's raised domain events (#43, #45). */
public final class DomainEventTranslator {

  private DomainEventTranslator() {}

  /** Pulls the account's domain events and publishes their integration counterparts. */
  public static void publish(UserAccount account, EventPublisher events) {
    for (DomainEvent event : account.pullDomainEvents()) {
      if (event instanceof AccountActivated a) {
        events.publish(
            new UserAccountActivated(
                a.userAccountId(), Mappings.toContract(a.accountType()), a.occurredAt()));
      } else if (event instanceof AccountLockedOut l) {
        events.publish(new AccountLocked(l.userAccountId(), l.occurredAt()));
      }
    }
  }
}
