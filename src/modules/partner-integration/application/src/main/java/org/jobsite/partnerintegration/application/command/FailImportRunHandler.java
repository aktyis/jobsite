package org.jobsite.partnerintegration.application.command;

import java.time.Clock;
import java.util.Objects;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.partnerintegration.domain.repository.ImportRunRepository;

/** FAILED, {@code finished_at}; clears the file content. */
public final class FailImportRunHandler implements CommandHandler<FailImportRunCommand, Void> {

  private final ImportRunRepository runs;
  private final Clock clock;

  public FailImportRunHandler(ImportRunRepository runs, Clock clock) {
    this.runs = Objects.requireNonNull(runs, "runs");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  @Override
  public Class<FailImportRunCommand> commandType() {
    return FailImportRunCommand.class;
  }

  @Override
  public Result<Void> handle(FailImportRunCommand c) {
    runs.fail(c.runId(), clock.instant());
    return Result.success();
  }
}
