package org.jobsite.activitytracking.application.command;

import java.time.Clock;
import java.util.Objects;
import org.jobsite.activitytracking.application.query.PurgeRunViews;
import org.jobsite.activitytracking.contracts.api.PurgeRunView;
import org.jobsite.activitytracking.domain.model.ActivityTrackingErrors;
import org.jobsite.activitytracking.domain.model.PurgeRun;
import org.jobsite.activitytracking.domain.repository.PurgeRunRepository;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;

/** Fails a purge run (code PURGE_FAILED, stored on the run, never an HTTP status). */
public final class FailPurgeRunHandler
    implements CommandHandler<FailPurgeRunCommand, PurgeRunView> {

  private final PurgeRunRepository runs;
  private final Clock clock;

  public FailPurgeRunHandler(PurgeRunRepository runs, Clock clock) {
    this.runs = Objects.requireNonNull(runs, "runs");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  @Override
  public Class<FailPurgeRunCommand> commandType() {
    return FailPurgeRunCommand.class;
  }

  @Override
  public Result<PurgeRunView> handle(FailPurgeRunCommand command) {
    return runs.find(command.runId())
        .<Result<PurgeRunView>>map(run -> {
          PurgeRun failed = run.fail(clock.instant(), command.deletedCounts(), command.error());
          runs.save(failed);
          return Result.success(PurgeRunViews.of(failed));
        })
        .orElseGet(() -> Result.failure(ActivityTrackingErrors.purgeRunNotFound()));
  }
}
