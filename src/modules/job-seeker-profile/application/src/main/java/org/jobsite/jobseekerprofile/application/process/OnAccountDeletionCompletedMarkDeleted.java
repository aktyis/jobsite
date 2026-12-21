package org.jobsite.jobseekerprofile.application.process;

import org.jobsite.buildingblocks.application.IntegrationEventHandler;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.jobseekerprofile.application.command.MarkJobSeekerDeletedCommand;
import org.jobsite.jobseekerprofile.application.command.MarkJobSeekerDeletedHandler;
import org.jobsite.jobseekerprofile.contracts.events.AccountDeletionCompleted;

/** Own #53 → MarkJobSeekerDeleted in its own inbox unit (INV-15, G-EV-06). */
public final class OnAccountDeletionCompletedMarkDeleted
    implements IntegrationEventHandler<AccountDeletionCompleted> {

  private final MarkJobSeekerDeletedHandler markDeleted;

  public OnAccountDeletionCompletedMarkDeleted(MarkJobSeekerDeletedHandler markDeleted) {
    this.markDeleted = markDeleted;
  }

  @Override
  public Class<AccountDeletionCompleted> eventType() {
    return AccountDeletionCompleted.class;
  }

  @Override
  public String name() {
    return "job-seeker-profile.OnAccountDeletionCompletedMarkDeleted";
  }

  @Override
  public Result<Void> handle(EventEnvelope<AccountDeletionCompleted> envelope) {
    return markDeleted.handle(new MarkJobSeekerDeletedCommand(envelope.payload().jobSeekerId()));
  }
}
