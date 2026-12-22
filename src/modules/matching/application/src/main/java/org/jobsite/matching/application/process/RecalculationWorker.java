package org.jobsite.matching.application.process;

import java.time.Clock;
import java.time.Duration;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.jobsite.buildingblocks.application.CommandBus;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.matching.application.command.CleanUpSeekerMemberships;
import org.jobsite.matching.application.command.EnqueueSeekerRecalculations;
import org.jobsite.matching.application.command.GenerateShortlist;
import org.jobsite.matching.application.command.RecalculateCandidatesForJob;
import org.jobsite.matching.application.command.RecalculateMatchesForSeeker;
import org.jobsite.matching.application.command.RecalculationChunk;
import org.jobsite.matching.application.command.SetShortlistActiveView;
import org.jobsite.matching.application.command.WithdrawMatchesForJob;
import org.jobsite.matching.domain.model.RecalculationTask;
import org.jobsite.matching.domain.repository.RecalculationTaskRepository;

/**
 * Drains the recalculation queue: one claimed task at a time, one command (one transaction) per
 * chunk (G-XQ-19). A failed task is retried with a back-off and, after the last attempt, parked as
 * FAILED. Several nodes may run it: the claim is atomic and a crashed claim expires.
 */
public final class RecalculationWorker {

  private static final System.Logger LOG = System.getLogger(RecalculationWorker.class.getName());

  /** Seekers per batch of the ALL task. */
  static final int ALL_BATCH = 500;

  private static final long BACKOFF_BASE_SECONDS = 5;
  private static final long BACKOFF_MAX_SECONDS = 3600;

  private final CommandBus commands;
  private final RecalculationTaskRepository tasks;
  private final Clock clock;
  private final Duration lease;
  private final int maxAttempts;
  private final int chunkSize;

  public RecalculationWorker(
      CommandBus commands,
      RecalculationTaskRepository tasks,
      Clock clock,
      Duration lease,
      int maxAttempts,
      int chunkSize) {
    this.commands = Objects.requireNonNull(commands, "commands");
    this.tasks = Objects.requireNonNull(tasks, "tasks");
    this.clock = Objects.requireNonNull(clock, "clock");
    this.lease = Objects.requireNonNull(lease, "lease");
    this.maxAttempts = maxAttempts;
    this.chunkSize = chunkSize;
  }

  /** Runs one due task; false when there is none. */
  public boolean processNext() {
    Optional<RecalculationTask> claimed = tasks.claimNext(clock.instant(), lease);
    if (claimed.isEmpty()) {
      return false;
    }
    RecalculationTask task = claimed.get();
    String failure;
    try {
      failure = run(task);
    } catch (RuntimeException e) {
      failure = e.getClass().getSimpleName();
      LOG.log(
          System.Logger.Level.WARNING,
          "recalculation task failed: id="
              + task.id()
              + " type="
              + task.type()
              + " error="
              + failure);
    }
    if (failure == null) {
      tasks.markDone(task.id());
    } else if (task.attempts() + 1 >= maxAttempts) {
      tasks.markFailed(task.id(), failure);
    } else {
      tasks.markRetry(task.id(), failure, clock.instant().plus(backoff(task.attempts())));
    }
    return true;
  }

  /** Runs due tasks until none is left; returns how many ran (follow-up tasks included). */
  public int runUntilIdle() {
    int ran = 0;
    while (processNext()) {
      ran++;
    }
    return ran;
  }

  static Duration backoff(int attempts) {
    long seconds = BACKOFF_BASE_SECONDS << Math.min(attempts, 20);
    return Duration.ofSeconds(Math.min(seconds, BACKOFF_MAX_SECONDS));
  }

  /** Returns null on success, else the error code. */
  private String run(RecalculationTask task) {
    UUID target = task.targetId();
    return switch (task.type()) {
      case SEEKER -> recalculateSeeker(new JobSeekerId(target));
      case JOB -> recalculateJob(new JobPostingId(target));
      case JOB_WITHDRAW -> withdrawJob(new JobPostingId(target));
      case ALL -> enqueueAll();
      case SHORTLIST -> codeOf(commands.send(new GenerateShortlist(new JobPostingId(target))));
      case SHORTLIST_VIEW ->
          codeOf(commands.send(new SetShortlistActiveView(new JobPostingId(target))));
      case SEEKER_CLEANUP -> cleanUp(new JobSeekerId(target));
    };
  }

  private String recalculateSeeker(JobSeekerId seeker) {
    JobPostingId after = null;
    while (true) {
      Result<RecalculationChunk> chunk =
          commands.send(new RecalculateMatchesForSeeker(seeker, after));
      if (!chunk.isSuccess()) {
        return chunk.error().code();
      }
      if (!chunk.value().more()) {
        return null;
      }
      if (chunk.value().next() != null) {
        after = new JobPostingId(chunk.value().next());
      }
    }
  }

  private String recalculateJob(JobPostingId job) {
    JobSeekerId after = null;
    while (true) {
      Result<RecalculationChunk> chunk = commands.send(new RecalculateCandidatesForJob(job, after));
      if (!chunk.isSuccess()) {
        return chunk.error().code();
      }
      if (!chunk.value().more()) {
        return null;
      }
      if (chunk.value().next() != null) {
        after = new JobSeekerId(chunk.value().next());
      }
    }
  }

  private String withdrawJob(JobPostingId job) {
    while (true) {
      Result<Integer> withdrawn = commands.send(new WithdrawMatchesForJob(job));
      if (!withdrawn.isSuccess()) {
        return withdrawn.error().code();
      }
      if (withdrawn.value() < chunkSize) {
        return null;
      }
    }
  }

  private String enqueueAll() {
    JobSeekerId after = null;
    while (true) {
      Result<Optional<JobSeekerId>> next =
          commands.send(new EnqueueSeekerRecalculations(after, ALL_BATCH));
      if (!next.isSuccess()) {
        return next.error().code();
      }
      if (next.value().isEmpty()) {
        return null;
      }
      after = next.value().get();
    }
  }

  private String cleanUp(JobSeekerId seeker) {
    while (true) {
      Result<Boolean> more = commands.send(new CleanUpSeekerMemberships(seeker));
      if (!more.isSuccess()) {
        return more.error().code();
      }
      if (!more.value()) {
        return null;
      }
    }
  }

  private static String codeOf(Result<?> result) {
    return result.isSuccess() ? null : result.error().code();
  }
}
