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

/** Completes a purge run. */
public final class FinishPurgeRunHandler
    implements CommandHandler<FinishPurgeRunCommand, PurgeRunView> {

  private final PurgeRunRepository runs;
  private final Clock clock;

  public FinishPurgeRunHandler(PurgeRunRepository runs, Clock clock) {
    this.runs = Objects.requireNonNull(runs, "runs");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  @Override
  public Class<FinishPurgeRunCommand> commandType() {
    return FinishPurgeRunCommand.class;
  }

  @Override
  public Result<PurgeRunView> handle(FinishPurgeRunCommand command) {
    return runs.find(command.runId())
        .<Result<PurgeRunView>>map(run -> {
          PurgeRun done = run.complete(clock.instant(), command.deletedCounts());
          runs.save(done);
          return Result.success(PurgeRunViews.of(done));
        })
        .orElseGet(() -> Result.failure(ActivityTrackingErrors.purgeRunNotFound()));
  }
}
