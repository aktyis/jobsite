package org.jobsite.activitytracking.application.process;

import java.time.Duration;
import java.time.Instant;
import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.jobsite.activitytracking.application.command.FailPurgeRunCommand;
import org.jobsite.activitytracking.application.command.FinishPurgeRunCommand;
import org.jobsite.activitytracking.application.command.PurgeActivityBatchCommand;
import org.jobsite.activitytracking.application.command.StartPurgeRunCommand;
import org.jobsite.activitytracking.contracts.api.PurgeRunView;
import org.jobsite.activitytracking.domain.model.ActivityTrackingErrors;
import org.jobsite.activitytracking.domain.model.ActivityType;
import org.jobsite.activitytracking.domain.policy.RetentionPolicy;
import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.application.CommandBus;
import org.jobsite.buildingblocks.application.MessageContext;
import org.jobsite.buildingblocks.domain.IdGenerator;
import org.jobsite.buildingblocks.domain.Result;

/**
 * {@code PurgeExpiredActivity} (Q-BC10-P05): a run of separate system commands, one transaction
 * each, so batches that succeeded stay committed when a later batch fails. Never throws: a failure
 * is stored on the run as {@code FAILED} (error text without exception messages) and the next daily
 * run retries. INV-BC10-07: only {@code occurredAt < asOf - retention(type)}.
 */
public final class RetentionPurgeProcess {

  private static final System.Logger LOG = System.getLogger(RetentionPurgeProcess.class.getName());

  private final CommandBus commands;
  private final RetentionPolicy retention;
  private final int batchSize;
  private final IdGenerator ids;

  public RetentionPurgeProcess(
      CommandBus commands, RetentionPolicy retention, int batchSize, IdGenerator ids) {
    this.commands = Objects.requireNonNull(commands, "commands");
    this.retention = Objects.requireNonNull(retention, "retention");
    if (batchSize < 1) {
      throw new IllegalArgumentException("batchSize must be >= 1, was " + batchSize);
    }
    this.batchSize = batchSize;
    this.ids = Objects.requireNonNull(ids, "ids");
  }

  /**
   * Runs one purge as of {@code asOf}.
   *
   * @return the completed run, or a {@code PURGE_FAILED} failure after the run was stored FAILED
   */
  public Result<PurgeRunView> run(Instant asOf) {
    Result<UUID> started = send(new StartPurgeRunCommand());
    if (started.isFailure()) {
      return Result.failure(started.error());
    }
    UUID runId = started.value();
    Map<ActivityType, Long> counts = new EnumMap<>(ActivityType.class);
    ActivityType current = null;
    try {
      for (ActivityType type : ActivityType.values()) {
        Duration keep = retention.retentionOf(type).orElse(null);
        if (keep == null) {
          continue;
        }
        current = type;
        counts.put(type, purgeType(type, asOf.minus(keep)));
      }
      return send(new FinishPurgeRunCommand(runId, counts));
    } catch (RuntimeException e) {
      String reason =
          (current == null ? "run" : current.name()) + " " + e.getClass().getSimpleName();
      LOG.log(System.Logger.Level.ERROR, "retention purge failed runId=" + runId + " " + reason);
      return fail(runId, counts, reason);
    }
  }

  private long purgeType(ActivityType type, Instant cutoff) {
    int size = batchSize;
    long total = 0;
    int deleted;
    do {
      Result<Integer> batch = send(new PurgeActivityBatchCommand(type, cutoff, size));
      if (batch.isFailure()) {
        throw new IllegalStateException(batch.error().code());
      }
      deleted = batch.value();
      total += deleted;
    } while (deleted >= size);
    return total;
  }

  private Result<PurgeRunView> fail(UUID runId, Map<ActivityType, Long> counts, String reason) {
    try {
      send(
          new FailPurgeRunCommand(
              runId, counts, ActivityTrackingErrors.PURGE_FAILED + ": " + reason));
    } catch (RuntimeException e) {
      LOG.log(System.Logger.Level.ERROR, "could not store the failed run runId=" + runId);
    }
    return Result.failure(ActivityTrackingErrors.purgeFailed(reason));
  }

  private <R> Result<R> send(Command<R> command) {
    return commands.send(command, MessageContext.system(ids.newUuid(), null));
  }
}
