package org.jobsite.notification.application.subscriber;

import java.util.Objects;
import org.jobsite.buildingblocks.application.IntegrationEventHandler;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.jobseekerprofile.contracts.events.AccountDeletionRequested;
import org.jobsite.notification.application.command.DeletionSnapshots;

/** #8 AccountDeletionRequested: contact snapshot, "request received" mail, purge (G-EV-06). */
public final class OnAccountDeletionRequested
    implements IntegrationEventHandler<AccountDeletionRequested> {

  public static final String NAME = Subscribers.PREFIX + "OnAccountDeletionRequested";

  private final DeletionSnapshots snapshots;

  public OnAccountDeletionRequested(DeletionSnapshots snapshots) {
    this.snapshots = Objects.requireNonNull(snapshots, "snapshots");
  }

  @Override
  public Class<AccountDeletionRequested> eventType() {
    return AccountDeletionRequested.class;
  }

  @Override
  public String name() {
    return NAME;
  }

  @Override
  public Result<Void> handle(EventEnvelope<AccountDeletionRequested> envelope) {
    AccountDeletionRequested e = envelope.payload();
    return snapshots.onRequested(e.jobSeekerId(), e.requestedAt(), envelope.eventId());
  }
}
