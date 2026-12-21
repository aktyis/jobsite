package org.jobsite.jobseekerprofile.application.command;

import java.time.Clock;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.application.EventPublisher;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.jobseekerprofile.contracts.events.AccountDeletionRequested;

/** Handles {@link RequestAccountDeletionCommand}. */
public final class RequestAccountDeletionHandler
    implements CommandHandler<RequestAccountDeletionCommand, Void> {

  private final Seekers seekers;
  private final EventPublisher events;
  private final Clock clock;

  public RequestAccountDeletionHandler(Seekers seekers, EventPublisher events, Clock clock) {
    this.seekers = seekers;
    this.events = events;
    this.clock = clock;
  }

  @Override
  public Class<RequestAccountDeletionCommand> commandType() {
    return RequestAccountDeletionCommand.class;
  }

  @Override
  public Result<Void> handle(RequestAccountDeletionCommand c) {
    Result<Void> r = seekers.change(c.jobSeekerId(), s -> s.requestDeletion(c.confirmed()));
    if (r.isSuccess()) {
      events.publish(new AccountDeletionRequested(c.jobSeekerId(), clock.instant()));
    }
    return r;
  }
}
