package org.jobsite.matching.application.process;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jobsite.buildingblocks.application.CommandBus;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.matching.application.Stubs;
import org.jobsite.matching.application.Stubs.Call;
import org.jobsite.matching.application.command.CleanUpSeekerMemberships;
import org.jobsite.matching.application.command.EnqueueSeekerRecalculations;
import org.jobsite.matching.application.command.GenerateShortlist;
import org.jobsite.matching.application.command.RecalculateCandidatesForJob;
import org.jobsite.matching.application.command.RecalculateMatchesForSeeker;
import org.jobsite.matching.application.command.RecalculationChunk;
import org.jobsite.matching.application.command.WithdrawMatchesForJob;
import org.jobsite.matching.domain.model.MatchingErrors;
import org.jobsite.matching.domain.model.RecalculationSummary;
import org.jobsite.matching.domain.model.RecalculationTask;
import org.jobsite.matching.domain.model.TaskStatus;
import org.jobsite.matching.domain.model.TaskType;
import org.jobsite.matching.domain.repository.RecalculationTaskRepository;
import org.junit.jupiter.api.Test;

class RecalculationWorkerTest {

  private static final Instant NOW = Instant.parse("2026-12-01T10:00:00Z");
  private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);
  private static final UUID TARGET = new UUID(7, 7);

  private final List<Call> log = new ArrayList<>();
  private final List<Object> sent = new ArrayList<>();
  private RecalculationTask task;
  private java.util.function.Function<Object, Object> busAnswer = c -> null;

  private RecalculationWorker worker(int maxAttempts, int chunkSize) {
    RecalculationTaskRepository tasks =
        Stubs.of(
            RecalculationTaskRepository.class,
            log,
            c -> {
              if (c.method().equals("claimNext")) {
                return Optional.ofNullable(task);
              }
              return Stubs.DEFAULT;
            });
    CommandBus bus =
        Stubs.of(
            CommandBus.class,
            log,
            c -> {
              Object command = c.args().get(0);
              sent.add(command);
              Object answer = busAnswer.apply(command);
              if (answer instanceof RuntimeException e) {
                throw e;
              }
              return answer;
            });
    return new RecalculationWorker(
        bus, tasks, CLOCK, Duration.ofMinutes(2), maxAttempts, chunkSize);
  }

  private static RecalculationTask task(TaskType type, int attempts) {
    return new RecalculationTask(
        42, type, TARGET, TaskStatus.RUNNING, attempts, NOW, NOW, null, NOW.plusSeconds(120));
  }

  private static RecalculationChunk chunk(UUID next, boolean more) {
    return new RecalculationChunk(RecalculationSummary.none(), next, more);
  }

  private List<Call> calls(String name) {
    return log.stream().filter(c -> c.name().equals(name)).toList();
  }

  @Test
  void backoffDoublesFromFiveSecondsAndIsCapped() {
    assertThat(RecalculationWorker.backoff(0)).isEqualTo(Duration.ofSeconds(5));
    assertThat(RecalculationWorker.backoff(1)).isEqualTo(Duration.ofSeconds(10));
    assertThat(RecalculationWorker.backoff(2)).isEqualTo(Duration.ofSeconds(20));
    assertThat(RecalculationWorker.backoff(9)).isEqualTo(Duration.ofSeconds(2560));
    assertThat(RecalculationWorker.backoff(10)).isEqualTo(Duration.ofSeconds(3600));
    assertThat(RecalculationWorker.backoff(20)).isEqualTo(Duration.ofSeconds(3600));
    assertThat(RecalculationWorker.backoff(500)).isEqualTo(Duration.ofSeconds(3600));
  }

  @Test
  void nothingDueMeansNothingRuns() {
    assertThat(worker(3, 10).processNext()).isFalse();
    assertThat(calls("CommandBus.send")).isEmpty();
    assertThat(calls("RecalculationTaskRepository.claimNext").get(0).args())
        .containsExactly(NOW, Duration.ofMinutes(2));
  }

  @Test
  void aSuccessfulTaskIsDone() {
    task = task(TaskType.SHORTLIST, 0);
    busAnswer = c -> Result.success(Optional.of(1));
    assertThat(worker(3, 10).processNext()).isTrue();
    assertThat(sent).containsExactly(new GenerateShortlist(new JobPostingId(TARGET)));
    assertThat(calls("RecalculationTaskRepository.markDone").get(0).args()).containsExactly(42L);
    assertThat(calls("RecalculationTaskRepository.markRetry")).isEmpty();
    assertThat(calls("RecalculationTaskRepository.markFailed")).isEmpty();
  }

  @Test
  void aFailedTaskRetriesWithBackoffUntilTheLastAttempt() {
    busAnswer = c -> Result.failure(MatchingErrors.upstreamUnavailable());
    task = task(TaskType.SHORTLIST, 1);
    worker(3, 10).processNext();
    assertThat(calls("RecalculationTaskRepository.markRetry").get(0).args())
        .containsExactly(
            42L, MatchingErrors.upstreamUnavailable().code(), NOW.plus(Duration.ofSeconds(10)));
    assertThat(calls("RecalculationTaskRepository.markFailed")).isEmpty();
    assertThat(calls("RecalculationTaskRepository.markDone")).isEmpty();

    log.clear();
    task = task(TaskType.SHORTLIST, 2);
    worker(3, 10).processNext();
    assertThat(calls("RecalculationTaskRepository.markFailed").get(0).args())
        .containsExactly(42L, MatchingErrors.upstreamUnavailable().code());
    assertThat(calls("RecalculationTaskRepository.markRetry")).isEmpty();
  }

  @Test
  void anExceptionIsReportedByItsClassName() {
    busAnswer = c -> new IllegalStateException("boom: secret");
    task = task(TaskType.SHORTLIST, 0);
    worker(5, 10).processNext();
    assertThat(calls("RecalculationTaskRepository.markRetry").get(0).args())
        .containsExactly(42L, "IllegalStateException", NOW.plusSeconds(5));
  }

  @Test
  void aSeekerTaskWalksTheChunksUsingTheCursor() {
    UUID u1 = new UUID(1, 1);
    UUID u2 = new UUID(1, 2);
    List<RecalculationChunk> answers =
        new ArrayList<>(List.of(chunk(u1, true), chunk(u2, true), chunk(null, false)));
    busAnswer = c -> Result.success(answers.remove(0));
    task = task(TaskType.SEEKER, 0);
    worker(3, 10).processNext();
    JobSeekerId seeker = new JobSeekerId(TARGET);
    assertThat(sent)
        .containsExactly(
            new RecalculateMatchesForSeeker(seeker, null),
            new RecalculateMatchesForSeeker(seeker, new JobPostingId(u1)),
            new RecalculateMatchesForSeeker(seeker, new JobPostingId(u2)));
    assertThat(calls("RecalculationTaskRepository.markDone")).hasSize(1);
  }

  @Test
  void aJobTaskWalksTheChunksUsingTheCursor() {
    UUID u1 = new UUID(2, 1);
    List<RecalculationChunk> answers =
        new ArrayList<>(List.of(chunk(u1, true), chunk(null, false)));
    busAnswer = c -> Result.success(answers.remove(0));
    task = task(TaskType.JOB, 0);
    worker(3, 10).processNext();
    JobPostingId job = new JobPostingId(TARGET);
    assertThat(sent)
        .containsExactly(
            new RecalculateCandidatesForJob(job, null),
            new RecalculateCandidatesForJob(job, new JobSeekerId(u1)));
  }

  @Test
  void aChunkFailureStopsTheTaskWithItsCode() {
    busAnswer = c -> Result.failure(MatchingErrors.upstreamUnavailable());
    task = task(TaskType.JOB, 4);
    worker(5, 10).processNext();
    assertThat(sent).hasSize(1);
    assertThat(calls("RecalculationTaskRepository.markFailed")).hasSize(1);
  }

  @Test
  void aWithdrawTaskRepeatsWhileTheChunkIsFull() {
    List<Integer> answers = new ArrayList<>(List.of(3, 3, 2));
    busAnswer = c -> Result.success(answers.remove(0));
    task = task(TaskType.JOB_WITHDRAW, 0);
    worker(3, 3).processNext();
    assertThat(sent).hasSize(3).allMatch(c -> c instanceof WithdrawMatchesForJob);

    sent.clear();
    log.clear();
    List<Integer> exact = new ArrayList<>(List.of(3, 0));
    busAnswer = c -> Result.success(exact.remove(0));
    worker(3, 3).processNext();
    assertThat(sent).as("exactly the chunk size asks again").hasSize(2);

    sent.clear();
    List<Integer> small = new ArrayList<>(List.of(2));
    busAnswer = c -> Result.success(small.remove(0));
    worker(3, 3).processNext();
    assertThat(sent).as("less than the chunk size is the last one").hasSize(1);
  }

  @Test
  void theAllTaskEnqueuesSeekersInBatchesOf500() {
    JobSeekerId s1 = new JobSeekerId(new UUID(3, 1));
    JobSeekerId s2 = new JobSeekerId(new UUID(3, 2));
    List<Optional<JobSeekerId>> answers =
        new ArrayList<>(List.of(Optional.of(s1), Optional.of(s2), Optional.empty()));
    busAnswer = c -> Result.success(answers.remove(0));
    task = task(TaskType.ALL, 0);
    worker(3, 10).processNext();
    assertThat(RecalculationWorker.ALL_BATCH).isEqualTo(500);
    assertThat(sent)
        .containsExactly(
            new EnqueueSeekerRecalculations(null, 500),
            new EnqueueSeekerRecalculations(s1, 500),
            new EnqueueSeekerRecalculations(s2, 500));
  }

  @Test
  void aCleanUpTaskRepeatsWhileThereIsMore() {
    List<Boolean> answers = new ArrayList<>(List.of(true, true, false));
    busAnswer = c -> Result.success(answers.remove(0));
    task = task(TaskType.SEEKER_CLEANUP, 0);
    worker(3, 10).processNext();
    assertThat(sent)
        .containsExactly(
            new CleanUpSeekerMemberships(new JobSeekerId(TARGET)),
            new CleanUpSeekerMemberships(new JobSeekerId(TARGET)),
            new CleanUpSeekerMemberships(new JobSeekerId(TARGET)));
  }

  @Test
  void runUntilIdleCountsTheTasksThatRan() {
    RecalculationTask t = task(TaskType.SHORTLIST, 0);
    List<RecalculationTask> queue = new ArrayList<>(List.of(t, t, t));
    RecalculationTaskRepository tasks =
        Stubs.of(
            RecalculationTaskRepository.class,
            log,
            c ->
                c.method().equals("claimNext")
                    ? (queue.isEmpty() ? Optional.empty() : Optional.of(queue.remove(0)))
                    : Stubs.DEFAULT);
    CommandBus bus = Stubs.of(CommandBus.class, log, c -> Result.success(Optional.of(1)));
    RecalculationWorker w =
        new RecalculationWorker(bus, tasks, CLOCK, Duration.ofMinutes(2), 3, 10);
    assertThat(w.runUntilIdle()).isEqualTo(3);
    assertThat(w.runUntilIdle()).isZero();
  }

  @Test
  void everyTaskTypeStopsAtTheFirstFailedCommandAndReportsItsCode() {
    String code = MatchingErrors.upstreamUnavailable().code();
    busAnswer = c -> Result.failure(MatchingErrors.upstreamUnavailable());
    for (TaskType type : TaskType.values()) {
      sent.clear();
      log.clear();
      task = task(type, 4);
      worker(5, 10).processNext();
      assertThat(sent).as("%s sends once", type).hasSize(1);
      assertThat(calls("RecalculationTaskRepository.markFailed").get(0).args())
          .as("%s", type)
          .containsExactly(42L, code);
    }
  }

  @Test
  void aSeekerAndAJobTaskKeepTheCursorWhenNoNextIsGiven() {
    List<RecalculationChunk> answers =
        new ArrayList<>(List.of(chunk(null, true), chunk(null, false)));
    busAnswer = c -> Result.success(answers.remove(0));
    task = task(TaskType.SEEKER, 0);
    worker(3, 10).processNext();
    assertThat(sent).hasSize(2);
    assertThat(sent.get(1))
        .isEqualTo(new RecalculateMatchesForSeeker(new JobSeekerId(TARGET), null));
  }
}
