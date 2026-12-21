package org.jobsite.jobseekerprofile.application.command;

import java.time.Clock;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.jobseekerprofile.domain.model.JobSeekerProfileErrors;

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
        .repository()
        .findByIdForUpdate(c.jobSeekerId())
        .map(s -> {
          Result<Boolean> r = s.markDeleted(clock.instant());
          if (r.isSuccess() && r.value()) {
            seekers.repository().save(s);
          }
          return r.map(changed -> (Void) null);
        })
        .orElseGet(() -> Result.failure(JobSeekerProfileErrors.notFound()));
  }
}
