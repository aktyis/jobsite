package org.jobsite.identityaccess.application.subscriber;

import java.util.Objects;
import org.jobsite.buildingblocks.application.IntegrationEventHandler;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.identityaccess.application.process.StartIdentityPurgeCommand;
import org.jobsite.identityaccess.application.process.StartIdentityPurgeHandler;
import org.jobsite.jobseekerprofile.contracts.events.AccountDeletionRequested;

/**
 * #8 AccountDeletionRequested → {@link StartIdentityPurgeHandler} called directly inside the inbox
 * transaction (KF-5); causation = this eventId, correlation = the envelope's (Q-BC01-P02).
 */
public final class OnAccountDeletionRequested
    implements IntegrationEventHandler<AccountDeletionRequested> {

  public static final String NAME = "identity-access.AccountDeletionRequestedSubscriber";

  private final StartIdentityPurgeHandler start;

  public OnAccountDeletionRequested(StartIdentityPurgeHandler start) {
    this.start = Objects.requireNonNull(start, "start");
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
    return start.handle(
        new StartIdentityPurgeCommand(
            new UserAccountId(envelope.payload().jobSeekerId().value()),
            envelope.eventId(),
            envelope.correlationId()));
  }
}
