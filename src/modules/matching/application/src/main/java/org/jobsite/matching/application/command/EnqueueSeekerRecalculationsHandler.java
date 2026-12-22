package org.jobsite.matching.application.command;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.matching.domain.model.TaskType;

/** One batch of the ALL task. */
public final class EnqueueSeekerRecalculationsHandler
    implements CommandHandler<EnqueueSeekerRecalculations, Optional<JobSeekerId>> {

  private final CommandDependencies d;

  public EnqueueSeekerRecalculationsHandler(CommandDependencies deps) {
    this.d = Objects.requireNonNull(deps, "deps");
  }

  @Override
  public Class<EnqueueSeekerRecalculations> commandType() {
    return EnqueueSeekerRecalculations.class;
  }

  @Override
  public Result<Optional<JobSeekerId>> handle(EnqueueSeekerRecalculations c) {
    Instant now = d.clock().instant();
    List<JobSeekerId> ids = d.seekerViews().findAllIds(c.after(), c.limit());
    for (JobSeekerId id : ids) {
      d.tasks().enqueue(TaskType.SEEKER, id.value(), now);
    }
    if (ids.size() < c.limit()) {
      return Result.success(Optional.empty());
    }
    return Result.success(Optional.of(ids.get(ids.size() - 1)));
  }
}
