package org.jobsite.activitytracking.application.command;

import java.util.Objects;
import org.jobsite.activitytracking.domain.repository.ActivityRecordRepository;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;

/** One batch, one transaction (Q-BC10-P05); business types are never purged (INV-BC10-06). */
public final class PurgeActivityBatchHandler
    implements CommandHandler<PurgeActivityBatchCommand, Integer> {

  private final ActivityRecordRepository records;

  public PurgeActivityBatchHandler(ActivityRecordRepository records) {
    this.records = Objects.requireNonNull(records, "records");
  }

  @Override
  public Class<PurgeActivityBatchCommand> commandType() {
    return PurgeActivityBatchCommand.class;
  }

  @Override
  public Result<Integer> handle(PurgeActivityBatchCommand command) {
    if (command.type().business()) {
      return Result.success(0);
    }
    return Result.success(
        records.deleteExpiredBatch(command.type(), command.cutoff(), command.limit()));
  }
}
