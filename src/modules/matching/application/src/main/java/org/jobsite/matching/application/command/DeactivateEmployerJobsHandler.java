package org.jobsite.matching.application.command;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.matching.domain.model.TaskType;

/** #21d: every job of the employer stops being recommendable; the matches are withdrawn. */
public final class DeactivateEmployerJobsHandler
    implements CommandHandler<DeactivateEmployerJobs, Integer> {

  private final CommandDependencies d;

  public DeactivateEmployerJobsHandler(CommandDependencies deps) {
    this.d = Objects.requireNonNull(deps, "deps");
  }

  @Override
  public Class<DeactivateEmployerJobs> commandType() {
    return DeactivateEmployerJobs.class;
  }

  @Override
  public Result<Integer> handle(DeactivateEmployerJobs c) {
    Instant now = d.clock().instant();
    List<JobPostingId> changed = d.jobViews().setEmployerActive(c.id(), false);
    for (JobPostingId job : changed) {
      d.tasks().enqueue(TaskType.JOB_WITHDRAW, job.value(), now);
    }
    return Result.success(changed.size());
  }
}
