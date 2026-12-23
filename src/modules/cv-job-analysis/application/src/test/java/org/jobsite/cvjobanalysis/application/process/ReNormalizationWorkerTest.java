package org.jobsite.cvjobanalysis.application.process;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.jobsite.buildingblocks.application.CommandBus;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.TaxonomyVersion;
import org.jobsite.cvjobanalysis.application.Stubs;
import org.jobsite.cvjobanalysis.domain.model.ReNormalizationTask;
import org.jobsite.cvjobanalysis.domain.model.TaskTargetType;
import org.jobsite.cvjobanalysis.domain.repository.ReNormalizationTaskRepository;
import org.junit.jupiter.api.Test;

class ReNormalizationWorkerTest {

  private static final Instant NOW = Instant.parse("2026-12-23T10:00:00Z");
  private final Stubs.Stub<ReNormalizationTaskRepository> tasks =
      Stubs.of(ReNormalizationTaskRepository.class);
  private final Stubs.Stub<CommandBus> bus = Stubs.of(CommandBus.class);
  private final List<String> marks = new ArrayList<>();

  private static ReNormalizationTask task(int attempts) {
    return ReNormalizationTask.restore(
        UUID.randomUUID(),
        TaskTargetType.SEEKER,
        UUID.randomUUID(),
        new TaxonomyVersion(2),
        attempts);
  }

  private ReNormalizationWorker worker() {
    tasks.answer("markFailed", a -> marks.add("failed:" + a[1]));
    tasks.answer("markRetry", a -> marks.add("retry:" + a[1]));
    return new ReNormalizationWorker(
        bus.proxy, tasks.proxy, 50, Clock.fixed(NOW, ZoneOffset.UTC), UUID::randomUUID);
  }

  @Test
  void countsOnlyTheFinishedTasks() {
    tasks.answer("fetchPending", a -> List.of(task(0), task(0), task(0)));
    int[] n = {0};
    bus.answer(
        "send",
        a -> ++n[0] == 2 ? Result.failure(Error.validation("TEST_BAD", "bad")) : Result.success());
    assertThat(worker().processNext()).isEqualTo(2);
    assertThat(marks).containsExactly("failed:TEST_BAD");
  }

  @Test
  void unavailableIsRetriedUntilTheFifthAttempt() {
    tasks.answer("fetchPending", a -> List.of(task(3), task(4)));
    bus.answer("send", a -> Result.failure(Error.unavailable("TEST_DOWN", "down")));
    assertThat(worker().processNext()).isZero();
    assertThat(marks).containsExactly("retry:TEST_DOWN", "failed:TEST_DOWN");
  }

  @Test
  void anExceptionFromTheBusIsTreatedAsUnavailable() {
    tasks.answer("fetchPending", a -> List.of(task(0)));
    bus.answer(
        "send",
        a -> {
          throw new IllegalStateException("boom");
        });
    assertThat(worker().processNext()).isZero();
    assertThat(marks).containsExactly("retry:CV_JOB_ANALYSIS_UPSTREAM_UNAVAILABLE");
  }
}
