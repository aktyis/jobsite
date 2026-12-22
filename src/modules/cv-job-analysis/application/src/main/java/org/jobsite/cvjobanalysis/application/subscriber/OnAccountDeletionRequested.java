package org.jobsite.cvjobanalysis.application.subscriber;

import java.time.Clock;
import java.util.Objects;
import org.jobsite.buildingblocks.application.EventPublisher;
import org.jobsite.buildingblocks.application.IntegrationEventHandler;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.cvjobanalysis.application.command.PurgeSeekerData;
import org.jobsite.cvjobanalysis.application.command.PurgeSeekerDataHandler;
import org.jobsite.jobseekerprofile.contracts.events.AccountDeletionRequested;
import org.jobsite.jobseekerprofile.contracts.events.PurgeContext;
import org.jobsite.jobseekerprofile.contracts.events.SeekerDataPurged;

/**
 * #8 AccountDeletionRequested: purge and acknowledge with #46 (CVA) in the same transaction. The
 * acknowledgement is built here only (R10): the command module stays free of BC-04 contracts.
 */
public final class OnAccountDeletionRequested
    implements IntegrationEventHandler<AccountDeletionRequested> {

  public static final String NAME = Subscribers.PREFIX + "OnAccountDeletionRequested";

  private final PurgeSeekerDataHandler handler;
  private final EventPublisher events;
  private final Clock clock;

  public OnAccountDeletionRequested(
      PurgeSeekerDataHandler handler, EventPublisher events, Clock clock) {
    this.handler = Objects.requireNonNull(handler, "handler");
    this.events = Objects.requireNonNull(events, "events");
    this.clock = Objects.requireNonNull(clock, "clock");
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
    Result<Integer> purged = handler.handle(new PurgeSeekerData(e.jobSeekerId()));
    if (purged.isFailure()) {
      return Result.failure(purged.error());
    }
    events.publish(new SeekerDataPurged(e.jobSeekerId(), PurgeContext.CVA, clock.instant()));
    return Result.success();
  }
}
