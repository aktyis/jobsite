package org.jobsite.matching.application.command;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.matching.domain.model.JobMatchingView;
import org.jobsite.matching.domain.model.TaskType;

/** #51: the jobs that are still recommendable get their candidates recalculated. */
public final class ReactivateEmployerJobsHandler
    implements CommandHandler<ReactivateEmployerJobs, Integer> {

  private final CommandDependencies d;

  public ReactivateEmployerJobsHandler(CommandDependencies deps) {
    this.d = Objects.requireNonNull(deps, "deps");
  }

  @Override
  public Class<ReactivateEmployerJobs> commandType() {
    return ReactivateEmployerJobs.class;
  }

  @Override
  public Result<Integer> handle(ReactivateEmployerJobs c) {
    Instant now = d.clock().instant();
    List<JobPostingId> changed = d.jobViews().setEmployerActive(c.id(), true);
    for (JobMatchingView view : d.jobViews().findByIds(changed)) {
      if (view.recommendable()) {
        d.tasks().enqueue(TaskType.JOB, view.jobPostingId().value(), now);
      }
    }
    return Result.success(changed.size());
  }
}
