package org.jobsite.jobseekerprofile.application.command;

import java.time.Clock;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.application.EventPublisher;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.jobseekerprofile.contracts.events.JobSeekerDeactivated;

/** Handles {@link DeactivateJobSeekerCommand}. */
public final class DeactivateJobSeekerHandler
    implements CommandHandler<DeactivateJobSeekerCommand, Void> {

  private final Seekers seekers;
  private final EventPublisher events;
  private final Clock clock;

  public DeactivateJobSeekerHandler(Seekers seekers, EventPublisher events, Clock clock) {
    this.seekers = seekers;
    this.events = events;
    this.clock = clock;
  }

  @Override
  public Class<DeactivateJobSeekerCommand> commandType() {
    return DeactivateJobSeekerCommand.class;
  }

  @Override
  public Result<Void> handle(DeactivateJobSeekerCommand c) {
    Result<Void> r =
        seekers.change(
            c.jobSeekerId(),
            s -> s.deactivate(c.reason(), c.byAdmin(), c.confirmed(), clock.instant()));
    if (r.isSuccess()) {
      String reason = c.reason() == null ? null : c.reason().strip();
      events.publish(new JobSeekerDeactivated(c.jobSeekerId(), reason, c.byAdmin()));
    }
    return r;
  }
}
