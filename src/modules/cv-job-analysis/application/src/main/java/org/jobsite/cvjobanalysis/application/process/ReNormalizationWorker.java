package org.jobsite.cvjobanalysis.application.process;

import java.time.Clock;
import java.util.Objects;
import org.jobsite.buildingblocks.application.CommandBus;
import org.jobsite.buildingblocks.application.MessageContext;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.ErrorKind;
import org.jobsite.buildingblocks.domain.IdGenerator;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.cvjobanalysis.application.command.ProcessReNormalizationTask;
import org.jobsite.cvjobanalysis.domain.model.CvJobAnalysisErrors;
import org.jobsite.cvjobanalysis.domain.model.ReNormalizationTask;
import org.jobsite.cvjobanalysis.domain.repository.ReNormalizationTaskRepository;

/**
 * Re-normalization worker (Q-BC09-P09): one transaction per task. Failures are marked after the
 * task's own transaction rolled back: a business failure is FAILED at once, an unavailable
 * dependency is retried until the fifth attempt.
 */
public final class ReNormalizationWorker {

  private static final System.Logger LOG = System.getLogger(ReNormalizationWorker.class.getName());

  private final CommandBus commands;
  private final ReNormalizationTaskRepository tasks;
  private final int batch;
  private final Clock clock;
  private final IdGenerator ids;

  public ReNormalizationWorker(
      CommandBus commands,
      ReNormalizationTaskRepository tasks,
      int batch,
      Clock clock,
      IdGenerator ids) {
    this.commands = Objects.requireNonNull(commands, "commands");
    this.tasks = Objects.requireNonNull(tasks, "tasks");
    this.batch = batch;
    this.clock = Objects.requireNonNull(clock, "clock");
    this.ids = Objects.requireNonNull(ids, "ids");
  }

  /** One batch; returns the number of tasks that finished DONE. */
  public int processNext() {
    int done = 0;
    for (ReNormalizationTask task : tasks.fetchPending(batch)) {
      Result<Void> r = send(task);
      if (r.isSuccess()) {
        done++;
      } else {
        markFailure(task, r.error());
      }
    }
    return done;
  }

  private Result<Void> send(ReNormalizationTask task) {
    try {
      return commands.send(
          new ProcessReNormalizationTask(task.id()), MessageContext.system(ids.newUuid(), null));
    } catch (RuntimeException ex) {
      LOG.log(
          System.Logger.Level.WARNING,
          "re-normalization task failed: taskId="
              + task.id()
              + " error="
              + ex.getClass().getSimpleName());
      return Result.failure(CvJobAnalysisErrors.upstreamUnavailable());
    }
  }

  private void markFailure(ReNormalizationTask task, Error error) {
    if (error.kind() == ErrorKind.UNAVAILABLE && !task.exhaustedAfterNextFailure()) {
      tasks.markRetry(task.id(), error.code());
    } else {
      tasks.markFailed(task.id(), error.code(), clock.instant());
    }
  }
}
