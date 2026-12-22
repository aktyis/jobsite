package org.jobsite.matching.application.command;

import java.util.Objects;
import java.util.UUID;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.matching.domain.model.TaskType;

/** Own #18: one ALL task re-ranks every seeker against the new policy. */
public final class ScheduleFullRecalculationHandler
    implements CommandHandler<ScheduleFullRecalculation, Void> {

  /** The ALL task has no target of its own. */
  public static final UUID PLATFORM_TARGET = new UUID(0L, 0L);

  private final CommandDependencies d;

  public ScheduleFullRecalculationHandler(CommandDependencies deps) {
    this.d = Objects.requireNonNull(deps, "deps");
  }

  @Override
  public Class<ScheduleFullRecalculation> commandType() {
    return ScheduleFullRecalculation.class;
  }

  @Override
  public Result<Void> handle(ScheduleFullRecalculation c) {
    d.tasks().enqueue(TaskType.ALL, PLATFORM_TARGET, d.clock().instant());
    return Result.success();
  }
}
