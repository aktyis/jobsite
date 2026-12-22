package org.jobsite.cvjobanalysis.application.command;

import java.util.Objects;
import java.util.Optional;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.cvjobanalysis.domain.model.ReNormalizationTask;

/**
 * Runs one task: the same rebuild logic as the event handlers, called directly (K-47). Success
 * marks the task DONE in the same transaction; a failure is marked by the worker after the
 * rollback.
 */
public final class ProcessReNormalizationTaskHandler
    implements CommandHandler<ProcessReNormalizationTask, Void> {

  private final CommandDependencies d;
  private final PurgeGuard guard;
  private final RebuildSeekerProfileHandler seekers;
  private final AnalyzeJobPostingHandler jobs;

  public ProcessReNormalizationTaskHandler(
      CommandDependencies deps,
      PurgeGuard guard,
      RebuildSeekerProfileHandler seekers,
      AnalyzeJobPostingHandler jobs) {
    this.d = Objects.requireNonNull(deps, "deps");
    this.guard = Objects.requireNonNull(guard, "guard");
    this.seekers = Objects.requireNonNull(seekers, "seekers");
    this.jobs = Objects.requireNonNull(jobs, "jobs");
  }

  @Override
  public Class<ProcessReNormalizationTask> commandType() {
    return ProcessReNormalizationTask.class;
  }

  @Override
  public Result<Void> handle(ProcessReNormalizationTask c) {
    Optional<ReNormalizationTask> found = d.tasks().claimPending(c.taskId());
    if (found.isEmpty()) {
      return Result.success();
    }
    ReNormalizationTask task = found.get();
    Result<?> done =
        switch (task.targetType()) {
          case SEEKER -> {
            JobSeekerId seeker = new JobSeekerId(task.targetId());
            if (guard.blocks(seeker, "ProcessReNormalizationTask")) {
              yield Result.success();
            }
            yield seekers.handle(new RebuildSeekerProfile(seeker, RebuildReason.TAXONOMY));
          }
          case JOB ->
              jobs.handle(
                  new AnalyzeJobPosting(
                      new JobPostingId(task.targetId()), AnalysisReason.TAXONOMY));
        };
    if (done.isFailure()) {
      return Result.failure(done.error());
    }
    d.tasks().markDone(task.id(), d.clock().instant());
    return Result.success();
  }
}
