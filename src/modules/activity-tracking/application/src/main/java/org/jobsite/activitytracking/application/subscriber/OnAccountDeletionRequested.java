package org.jobsite.activitytracking.application.subscriber;

import java.time.Clock;
import java.util.Objects;
import org.jobsite.activitytracking.application.command.PurgeSeekerActivityService;
import org.jobsite.activitytracking.application.command.SeekerPurgeResult;
import org.jobsite.buildingblocks.application.EventPublisher;
import org.jobsite.buildingblocks.application.IntegrationEventHandler;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.jobseekerprofile.contracts.events.AccountDeletionRequested;
import org.jobsite.jobseekerprofile.contracts.events.PurgeContext;
import org.jobsite.jobseekerprofile.contracts.events.SeekerDataPurged;

/**
 * #8 to #46 (T-SAGA-AccountDeletion-16): purges the seeker's activity and always acknowledges with
 * BC-04's {@code SeekerDataPurged(ACT)}, also for an already purged or unknown seeker. This is the
 * only place that builds the BC-04 event (R10). The purge and the outbox row are one transaction.
 */
public final class OnAccountDeletionRequested
    implements IntegrationEventHandler<AccountDeletionRequested> {

  private final PurgeSeekerActivityService service;
  private final EventPublisher events;
  private final Clock clock;

  public OnAccountDeletionRequested(
      PurgeSeekerActivityService service, EventPublisher events, Clock clock) {
    this.service = Objects.requireNonNull(service, "service");
    this.events = Objects.requireNonNull(events, "events");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  @Override
  public Class<AccountDeletionRequested> eventType() {
    return AccountDeletionRequested.class;
  }

  /** Name fixed by the plan (rule 4); the class is named On... for N03. */
  @Override
  public String name() {
    return TrackingSubscriber.PREFIX + "AccountDeletionRequestedSubscriber";
  }

  @Override
  public Result<Void> handle(EventEnvelope<AccountDeletionRequested> envelope) {
    SeekerPurgeResult purged = service.purge(envelope.payload().jobSeekerId(), clock.instant());
    events.publish(
        new SeekerDataPurged(
            envelope.payload().jobSeekerId(), PurgeContext.ACT, purged.purgedAt()));
    return Result.success();
  }
}
