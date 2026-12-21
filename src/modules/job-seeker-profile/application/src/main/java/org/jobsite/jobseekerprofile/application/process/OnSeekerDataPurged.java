package org.jobsite.jobseekerprofile.application.process;

import java.time.Clock;
import java.util.Optional;
import org.jobsite.buildingblocks.application.EventPublisher;
import org.jobsite.buildingblocks.application.IntegrationEventHandler;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.jobseekerprofile.contracts.events.AccountDeletionCompleted;
import org.jobsite.jobseekerprofile.contracts.events.SeekerDataPurged;
import org.jobsite.jobseekerprofile.domain.model.JobSeekerProfileErrors;
import org.jobsite.jobseekerprofile.domain.model.deletion.AccountDeletion;
import org.jobsite.jobseekerprofile.domain.model.deletion.AckOutcome;
import org.jobsite.jobseekerprofile.domain.model.deletion.DeletionContext;
import org.jobsite.jobseekerprofile.domain.repository.AccountDeletionRepository;

/**
 * #46 → records the ack (SAGA-AD-2). The process row is loaded with a row lock (P3-BC04-T-ACKRACE),
 * so concurrent acks are serialised and the 7th one completes the process and publishes #53 exactly
 * once, in the same transaction as the state change.
 */
public final class OnSeekerDataPurged implements IntegrationEventHandler<SeekerDataPurged> {

  private final AccountDeletionRepository deletions;
  private final EventPublisher events;
  private final Clock clock;

  public OnSeekerDataPurged(
      AccountDeletionRepository deletions, EventPublisher events, Clock clock) {
    this.deletions = deletions;
    this.events = events;
    this.clock = clock;
  }

  @Override
  public Class<SeekerDataPurged> eventType() {
    return SeekerDataPurged.class;
  }

  @Override
  public String name() {
    return "job-seeker-profile.AccountDeletionAckHandler";
  }

  @Override
  public Result<Void> handle(EventEnvelope<SeekerDataPurged> envelope) {
    SeekerDataPurged e = envelope.payload();
    Optional<AccountDeletion> found = deletions.findByIdForUpdate(e.jobSeekerId());
    if (found.isEmpty()) {
      return Result.failure(JobSeekerProfileErrors.deletionNotFoundRetry());
    }
    AccountDeletion process = found.get();
    AckOutcome outcome =
        process.acknowledge(
            DeletionContext.valueOf(e.context().name()),
            e.purgedAt(),
            envelope.eventId(),
            clock.instant());
    if (outcome == AckOutcome.IGNORED) {
      return Result.success();
    }
    deletions.save(process);
    if (outcome == AckOutcome.COMPLETED) {
      events.publish(
          new AccountDeletionCompleted(
              process.jobSeekerId(), process.requestedAt(), process.completedAt()));
    }
    return Result.success();
  }
}
