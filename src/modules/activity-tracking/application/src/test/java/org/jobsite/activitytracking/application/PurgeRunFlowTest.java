package org.jobsite.activitytracking.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import org.jobsite.activitytracking.application.command.FailPurgeRunCommand;
import org.jobsite.activitytracking.application.command.FailPurgeRunHandler;
import org.jobsite.activitytracking.application.command.FinishPurgeRunCommand;
import org.jobsite.activitytracking.application.command.FinishPurgeRunHandler;
import org.jobsite.activitytracking.application.command.PurgeActivityBatchCommand;
import org.jobsite.activitytracking.application.command.StartPurgeRunCommand;
import org.jobsite.activitytracking.application.process.RetentionPurgeProcess;
import org.jobsite.activitytracking.application.query.GetPurgeRunsHandler;
import org.jobsite.activitytracking.application.query.GetPurgeRunsQuery;
import org.jobsite.activitytracking.domain.model.ActivityTrackingErrors;
import org.jobsite.activitytracking.domain.model.ActivityType;
import org.jobsite.activitytracking.domain.model.PurgeRun;
import org.jobsite.activitytracking.domain.model.PurgeRunStatus;
import org.jobsite.activitytracking.domain.policy.RetentionPolicy;
import org.jobsite.activitytracking.domain.policy.SignalWeightingPolicy;
import org.jobsite.activitytracking.domain.repository.PurgeRunRepository;
import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.application.CommandBus;
import org.jobsite.buildingblocks.application.MessageContext;
import org.jobsite.buildingblocks.domain.Result;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class PurgeRunFlowTest {

  private static final Instant T = Instant.parse("2026-03-01T00:00:00Z");
  private static final Clock CLOCK = Clock.fixed(T, ZoneOffset.UTC);

  private static final class Runs implements PurgeRunRepository {
    final Map<UUID, PurgeRun> byId = new LinkedHashMap<>();
    int saves;

    @Override
    public void save(PurgeRun run) {
      saves++;
      byId.put(run.runId(), run);
    }

    @Override
    public Optional<PurgeRun> find(UUID runId) {
      return Optional.ofNullable(byId.get(runId));
    }

    @Override
    public List<PurgeRun> findRecent(int limit) {
      return byId.values().stream().limit(limit).toList();
    }
  }

  // ---------------------------------------------------------------- handlers

  @Test
  @DisplayName("finish and fail: known run is stored with its new status, unknown run is not found")
  void finishAndFail() {
    Runs runs = new Runs();
    UUID id = UUID.randomUUID();
    runs.save(PurgeRun.start(id, T.minusSeconds(5)));
    runs.saves = 0;

    var done =
        new FinishPurgeRunHandler(runs, CLOCK)
            .handle(new FinishPurgeRunCommand(id, Map.of(ActivityType.JOB_VIEWED, 4L)));
    assertThat(done.isSuccess()).isTrue();
    assertThat(done.value()).isNotNull();
    assertThat(runs.byId.get(id).status()).isEqualTo(PurgeRunStatus.COMPLETED);
    assertThat(runs.saves).isOne();

    var failed =
        new FailPurgeRunHandler(runs, CLOCK).handle(new FailPurgeRunCommand(id, Map.of(), "boom"));
    assertThat(failed.isSuccess()).isTrue();
    assertThat(failed.value()).isNotNull();
    assertThat(runs.byId.get(id).status()).isEqualTo(PurgeRunStatus.FAILED);
    assertThat(runs.byId.get(id).error()).isEqualTo("boom");
    assertThat(runs.saves).isEqualTo(2);

    UUID unknown = UUID.randomUUID();
    var f1 =
        new FinishPurgeRunHandler(runs, CLOCK).handle(new FinishPurgeRunCommand(unknown, Map.of()));
    var f2 =
        new FailPurgeRunHandler(runs, CLOCK)
            .handle(new FailPurgeRunCommand(unknown, Map.of(), "x"));
    for (var r : List.of(f1, f2)) {
      assertThat(r.isSuccess()).isFalse();
      assertThat(r.error().code()).isEqualTo(ActivityTrackingErrors.PURGE_RUN_NOT_FOUND);
    }
    assertThat(runs.saves).isEqualTo(2);
  }

  @Test
  @DisplayName("GetPurgeRuns: limit 1 to 500 is accepted, 0 and 501 are INVALID_LIMIT")
  void limitBounds() {
    var handler = new GetPurgeRunsHandler(new Runs());
    for (int ok : new int[] {1, GetPurgeRunsHandler.MAX_LIMIT}) {
      assertThat(handler.handle(new GetPurgeRunsQuery(ok)).isSuccess()).isTrue();
    }
    for (int bad : new int[] {0, -1, GetPurgeRunsHandler.MAX_LIMIT + 1}) {
      var r = handler.handle(new GetPurgeRunsQuery(bad));
      assertThat(r.isSuccess()).isFalse();
      assertThat(r.error().code()).isEqualTo(ActivityTrackingErrors.INVALID_LIMIT);
    }
  }

  @Test
  @DisplayName("settings: batch size 1 is valid, 0 is rejected")
  void settingsBoundary() {
    var s =
        new ActivityTrackingSettings(
            SignalWeightingPolicy.defaults(), RetentionPolicy.defaults(), 1);
    assertThat(s.purgeBatchSize()).isOne();
    assertThatThrownBy(() ->
            new ActivityTrackingSettings(
                SignalWeightingPolicy.defaults(), RetentionPolicy.defaults(), 0))
        .isInstanceOf(IllegalArgumentException.class);
  }

  // ---------------------------------------------------------------- process

  private static final class Bus implements CommandBus {
    final List<Command<?>> sent = new ArrayList<>();
    Function<Command<?>, Result<?>> answer = c -> Result.success();

    @Override
    @SuppressWarnings("unchecked")
    public <R> Result<R> send(Command<R> command) {
      sent.add(command);
      return (Result<R>) answer.apply(command);
    }

    @Override
    public <R> Result<R> send(Command<R> command, MessageContext context) {
      return send(command);
    }
  }

  private static RetentionPurgeProcess process(Bus bus, int batch) {
    return new RetentionPurgeProcess(bus, RetentionPolicy.defaults(), batch, UUID::randomUUID);
  }

  @Test
  @DisplayName("process: batch size 1 accepted, 0 rejected")
  void processBatchBoundary() {
    process(new Bus(), 1);
    assertThatThrownBy(() -> process(new Bus(), 0)).isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("process: a failing start is returned as that error and nothing else is sent")
  void startFailure() {
    Bus bus = new Bus();
    bus.answer = c -> Result.failure(ActivityTrackingErrors.purgeFailed("db down"));

    var r = process(bus, 10).run(T);

    assertThat(r).isNotNull();
    assertThat(r.isSuccess()).isFalse();
    assertThat(r.error().code()).isEqualTo(ActivityTrackingErrors.PURGE_FAILED);
    assertThat(bus.sent).hasSize(1).first().isInstanceOf(StartPurgeRunCommand.class);
  }

  @Test
  @DisplayName(
      "process: a failing batch stores the run FAILED naming the type and returns PURGE_FAILED")
  void batchFailure() {
    Bus bus = new Bus();
    UUID runId = UUID.randomUUID();
    bus.answer =
        c -> {
          if (c instanceof StartPurgeRunCommand) {
            return Result.success(runId);
          }
          if (c instanceof PurgeActivityBatchCommand b) {
            return b.type() == ActivityType.JOB_VIEWED
                ? Result.failure(ActivityTrackingErrors.purgeFailed("x"))
                : Result.success(0);
          }
          return Result.success();
        };

    var r = process(bus, 10).run(T);

    assertThat(r).isNotNull();
    assertThat(r.isSuccess()).isFalse();
    assertThat(r.error().code()).isEqualTo(ActivityTrackingErrors.PURGE_FAILED);
    FailPurgeRunCommand fail = (FailPurgeRunCommand) bus.sent.get(bus.sent.size() - 1);
    assertThat(fail.runId()).isEqualTo(runId);
    assertThat(fail.error()).contains("JOB_VIEWED").startsWith(ActivityTrackingErrors.PURGE_FAILED);
  }

  @Test
  @DisplayName("process: when storing the failed run throws too, the result is still PURGE_FAILED")
  void failStoreThrows() {
    Bus bus = new Bus();
    UUID runId = UUID.randomUUID();
    bus.answer =
        c -> {
          if (c instanceof StartPurgeRunCommand) {
            return Result.success(runId);
          }
          if (c instanceof PurgeActivityBatchCommand) {
            throw new IllegalStateException("boom");
          }
          throw new IllegalStateException("cannot store");
        };

    var r = process(bus, 10).run(T);

    assertThat(r).isNotNull();
    assertThat(r.isSuccess()).isFalse();
    assertThat(r.error().code()).isEqualTo(ActivityTrackingErrors.PURGE_FAILED);
  }
}
