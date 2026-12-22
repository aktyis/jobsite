package org.jobsite.partnerintegration.application.command;

import java.util.Objects;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.partnerintegration.domain.repository.ImportRunRepository;

/** Stores a row error. */
public final class RecordImportRowErrorHandler
    implements CommandHandler<RecordImportRowErrorCommand, Void> {

  private final ImportRunRepository runs;

  public RecordImportRowErrorHandler(ImportRunRepository runs) {
    this.runs = Objects.requireNonNull(runs, "runs");
  }

  @Override
  public Class<RecordImportRowErrorCommand> commandType() {
    return RecordImportRowErrorCommand.class;
  }

  @Override
  public Result<Void> handle(RecordImportRowErrorCommand c) {
    runs.recordRowError(c.runId(), c.error());
    return Result.success();
  }
}
