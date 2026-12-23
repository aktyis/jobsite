package org.jobsite.jobseekerprofile.application.process;

import org.jobsite.buildingblocks.application.IntegrationEventHandler;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.jobseekerprofile.contracts.events.AccountDeletionRequested;
import org.jobsite.jobseekerprofile.domain.model.deletion.AccountDeletion;
import org.jobsite.jobseekerprofile.domain.model.deletion.AccountDeletionTimeoutPolicy;
import org.jobsite.jobseekerprofile.domain.repository.AccountDeletionRepository;

/**
 * Own #8 → the AccountDeletion process starts (SAGA-AD-1). A process that already exists is never
 * touched again: re-published or re-delivered #8 must not reset it (B-1).
 */
public final class OnAccountDeletionRequested
    implements IntegrationEventHandler<AccountDeletionRequested> {

  private final AccountDeletionRepository deletions;
  private final AccountDeletionTimeoutPolicy policy;

  public OnAccountDeletionRequested(
      AccountDeletionRepository deletions, AccountDeletionTimeoutPolicy policy) {
    this.deletions = deletions;
    this.policy = policy;
  }

  @Override
  public Class<AccountDeletionRequested> eventType() {
    return AccountDeletionRequested.class;
  }

  @Override
  public String name() {
    return "job-seeker-profile.AccountDeletionStartHandler";
  }

  @Override
  public Result<Void> handle(EventEnvelope<AccountDeletionRequested> envelope) {
    AccountDeletionRequested e = envelope.payload();
    if (deletions.findById(e.jobSeekerId()).isPresent()) {
      return Result.success();
    }
    deletions.save(
        AccountDeletion.start(
            e.jobSeekerId(),
            e.requestedAt(),
            policy,
            envelope.eventId(),
            envelope.correlationId()));
    return Result.success();
  }
}
