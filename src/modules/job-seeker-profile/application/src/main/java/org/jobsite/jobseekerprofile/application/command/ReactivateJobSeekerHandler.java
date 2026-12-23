package org.jobsite.jobseekerprofile.application.command;

import java.time.Clock;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.application.EventPublisher;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.jobseekerprofile.contracts.events.JobSeekerReactivated;

/** Handles {@link ReactivateJobSeekerCommand}. */
public final class ReactivateJobSeekerHandler
    implements CommandHandler<ReactivateJobSeekerCommand, Void> {

  private final Seekers seekers;
  private final EventPublisher events;
  private final Clock clock;

  public ReactivateJobSeekerHandler(Seekers seekers, EventPublisher events, Clock clock) {
    this.seekers = seekers;
    this.events = events;
    this.clock = clock;
  }

  @Override
  public Class<ReactivateJobSeekerCommand> commandType() {
    return ReactivateJobSeekerCommand.class;
  }

  @Override
  public Result<Void> handle(ReactivateJobSeekerCommand c) {
    Result<Void> r = seekers.change(c.jobSeekerId(), s -> s.reactivate(c.byAdmin()));
    if (r.isSuccess()) {
      events.publish(new JobSeekerReactivated(c.jobSeekerId(), c.byAdmin(), clock.instant()));
    }
    return r;
  }
}
