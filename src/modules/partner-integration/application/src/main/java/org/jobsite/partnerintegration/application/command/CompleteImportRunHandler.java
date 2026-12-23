package org.jobsite.partnerintegration.application.command;

import java.time.Clock;
import java.util.Objects;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.partnerintegration.domain.repository.ImportRunRepository;

/** COMPLETED, counts, {@code finished_at}; clears the file content. */
public final class CompleteImportRunHandler
    implements CommandHandler<CompleteImportRunCommand, Void> {

  private final ImportRunRepository runs;
  private final Clock clock;

  public CompleteImportRunHandler(ImportRunRepository runs, Clock clock) {
    this.runs = Objects.requireNonNull(runs, "runs");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  @Override
  public Class<CompleteImportRunCommand> commandType() {
    return CompleteImportRunCommand.class;
  }

  @Override
  public Result<Void> handle(CompleteImportRunCommand c) {
    runs.complete(
        c.runId(), c.totalRows(), c.accepted(), c.rejected(), c.unchanged(), clock.instant());
    return Result.success();
  }
}
