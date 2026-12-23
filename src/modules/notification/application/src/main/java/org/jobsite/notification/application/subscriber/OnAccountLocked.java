package org.jobsite.notification.application.subscriber;

import java.util.Map;
import java.util.Objects;
import org.jobsite.buildingblocks.application.IntegrationEventHandler;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.identityaccess.contracts.events.AccountLocked;
import org.jobsite.notification.application.command.NotificationDispatcher;
import org.jobsite.notification.domain.model.EventFacts;
import org.jobsite.notification.domain.model.NotificationType;

/** Consumes AccountLocked and dispatches its notification (package section 8.2). */
public final class OnAccountLocked implements IntegrationEventHandler<AccountLocked> {

  public static final String NAME = Subscribers.PREFIX + "OnAccountLocked";

  private final NotificationDispatcher dispatcher;

  public OnAccountLocked(NotificationDispatcher dispatcher) {
    this.dispatcher = Objects.requireNonNull(dispatcher, "dispatcher");
  }

  @Override
  public Class<AccountLocked> eventType() {
    return AccountLocked.class;
  }

  @Override
  public String name() {
    return NAME;
  }

  @Override
  public Result<Void> handle(EventEnvelope<AccountLocked> envelope) {
    AccountLocked e = envelope.payload();
    return Subscribers.outcome(
        dispatcher.dispatch(
            NotificationType.ACCOUNT_LOCKED_ALERT,
            EventFacts.forUser(e.userAccountId(), Map.of()),
            envelope.eventId()));
  }
}
