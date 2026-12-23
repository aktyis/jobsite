package org.jobsite.applicationtracking.application.subscriber;

import java.time.Clock;
import java.util.Objects;
import org.jobsite.applicationtracking.application.command.PurgeApplicantData;
import org.jobsite.applicationtracking.application.command.PurgeApplicantDataHandler;
import org.jobsite.buildingblocks.application.EventPublisher;
import org.jobsite.buildingblocks.application.IntegrationEventHandler;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.jobseekerprofile.contracts.events.AccountDeletionRequested;
import org.jobsite.jobseekerprofile.contracts.events.PurgeContext;
import org.jobsite.jobseekerprofile.contracts.events.SeekerDataPurged;

/**
 * #8 AccountDeletionRequested: purge and acknowledge with #46 (APP) in the same transaction, on
 * every delivery (BC-04 re-publishes #8 with a new event id when the saga stalls). The
 * acknowledgement is built here only (R10): the command module stays free of BC-04 contracts. A
 * failing publisher throws and rolls the purge back.
 */
public final class OnAccountDeletionRequested
    implements IntegrationEventHandler<AccountDeletionRequested> {

  public static final String NAME = Subscribers.PREFIX + "OnAccountDeletionRequested";

  private final PurgeApplicantDataHandler handler;
  private final EventPublisher events;
  private final Clock clock;

  public OnAccountDeletionRequested(
      PurgeApplicantDataHandler handler, EventPublisher events, Clock clock) {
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
    Result<Integer> purged =
        handler.handle(new PurgeApplicantData(e.jobSeekerId(), e.requestedAt()));
    if (purged.isFailure()) {
      return Result.failure(purged.error());
    }
    events.publish(new SeekerDataPurged(e.jobSeekerId(), PurgeContext.APP, clock.instant()));
    return Result.success();
  }
}
