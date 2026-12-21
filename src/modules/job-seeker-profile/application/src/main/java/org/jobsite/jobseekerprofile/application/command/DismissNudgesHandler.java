package org.jobsite.jobseekerprofile.application.command;

import java.time.Clock;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;

/** Handles {@link DismissNudgesCommand}. */
public final class DismissNudgesHandler implements CommandHandler<DismissNudgesCommand, Void> {

  private final Seekers seekers;
  private final Clock clock;

  public DismissNudgesHandler(Seekers seekers, Clock clock) {
    this.seekers = seekers;
    this.clock = clock;
  }

  @Override
  public Class<DismissNudgesCommand> commandType() {
    return DismissNudgesCommand.class;
  }

  @Override
  public Result<Void> handle(DismissNudgesCommand c) {
    return seekers.change(c.jobSeekerId(), s -> s.dismissNudges(clock.instant()));
  }
}
