package org.jobsite.notification.application.subscriber;

import java.util.Objects;
import org.jobsite.buildingblocks.application.IntegrationEventHandler;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.jobseekerprofile.contracts.events.AccountDeletionCompleted;
import org.jobsite.notification.application.command.DeletionSnapshots;

/** #53 AccountDeletionCompleted: the final confirmation to the snapshot address. */
public final class OnAccountDeletionCompleted
    implements IntegrationEventHandler<AccountDeletionCompleted> {

  public static final String NAME = Subscribers.PREFIX + "OnAccountDeletionCompleted";

  private final DeletionSnapshots snapshots;

  public OnAccountDeletionCompleted(DeletionSnapshots snapshots) {
    this.snapshots = Objects.requireNonNull(snapshots, "snapshots");
  }

  @Override
  public Class<AccountDeletionCompleted> eventType() {
    return AccountDeletionCompleted.class;
  }

  @Override
  public String name() {
    return NAME;
  }

  @Override
  public Result<Void> handle(EventEnvelope<AccountDeletionCompleted> envelope) {
    return snapshots.onCompleted(envelope.payload().jobSeekerId(), envelope.eventId());
  }
}
