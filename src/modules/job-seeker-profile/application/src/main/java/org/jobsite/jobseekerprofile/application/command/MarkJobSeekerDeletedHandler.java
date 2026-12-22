package org.jobsite.jobseekerprofile.application.command;

import java.time.Clock;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;

/** Handles {@link MarkJobSeekerDeletedCommand}. */
public final class MarkJobSeekerDeletedHandler
    implements CommandHandler<MarkJobSeekerDeletedCommand, Void> {

  private final Seekers seekers;
  private final Clock clock;

  public MarkJobSeekerDeletedHandler(Seekers seekers, Clock clock) {
    this.seekers = seekers;
    this.clock = clock;
  }

  @Override
  public Class<MarkJobSeekerDeletedCommand> commandType() {
    return MarkJobSeekerDeletedCommand.class;
  }

  @Override
  public Result<Void> handle(MarkJobSeekerDeletedCommand c) {
    // Already DELETED is a no-op without a write: the purge and its version bump happen once.
    return seekers
        .changeIfChanged(c.jobSeekerId(), s -> s.markDeleted(clock.instant()))
        .map(changed -> (Void) null);
  }
}
