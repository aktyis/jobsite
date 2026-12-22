package org.jobsite.activitytracking.application.command;

import java.time.Clock;
import java.util.Objects;
import java.util.UUID;
import org.jobsite.activitytracking.domain.model.PurgeRun;
import org.jobsite.activitytracking.domain.repository.PurgeRunRepository;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.IdGenerator;
import org.jobsite.buildingblocks.domain.Result;

/** Stores a new RUNNING purge run. */
public final class StartPurgeRunHandler implements CommandHandler<StartPurgeRunCommand, UUID> {

  private final PurgeRunRepository runs;
  private final Clock clock;
  private final IdGenerator ids;

  public StartPurgeRunHandler(PurgeRunRepository runs, Clock clock, IdGenerator ids) {
    this.runs = Objects.requireNonNull(runs, "runs");
    this.clock = Objects.requireNonNull(clock, "clock");
    this.ids = Objects.requireNonNull(ids, "ids");
  }

  @Override
  public Class<StartPurgeRunCommand> commandType() {
    return StartPurgeRunCommand.class;
  }

  @Override
  public Result<UUID> handle(StartPurgeRunCommand command) {
    PurgeRun run = PurgeRun.start(ids.newUuid(), clock.instant());
    runs.save(run);
    return Result.success(run.runId());
  }
}
