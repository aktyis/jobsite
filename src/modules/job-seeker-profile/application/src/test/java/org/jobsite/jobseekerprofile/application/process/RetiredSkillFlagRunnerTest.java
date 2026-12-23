package org.jobsite.jobseekerprofile.application.process;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.jobseekerprofile.application.process.DeletionSagaTest.T0;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.IntFunction;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.SkillCode;
import org.jobsite.buildingblocks.sharedkernel.TaxonomyVersion;
import org.jobsite.jobseekerprofile.application.command.FlagRetiredSkillsCommand;
import org.jobsite.jobseekerprofile.domain.model.RetiredSkillTask;
import org.jobsite.jobseekerprofile.domain.repository.RetiredSkillTaskRepository;
import org.junit.jupiter.api.Test;

/** Arch review S-3: one failing task never stalls the worker. */
class RetiredSkillFlagRunnerTest {

  /** Task queue with attempts and retry times. */
  static class Tasks implements RetiredSkillTaskRepository {
    final Map<JobSeekerId, RetiredSkillTask> rows = new LinkedHashMap<>();
    final Map<JobSeekerId, Integer> attempts = new LinkedHashMap<>();
    final Map<JobSeekerId, Instant> retryAt = new LinkedHashMap<>();

    @Override
    public void addIfAbsent(RetiredSkillTask task) {
      rows.putIfAbsent(task.jobSeekerId(), task);
    }

    @Override
    public List<RetiredSkillTask> findBatch(int limit) {
      return rows.values().stream().limit(limit).toList();
    }

    @Override
    public List<RetiredSkillTask> findDue(int limit, Instant now) {
      return rows.values().stream()
          .filter(t -> !retryAt.getOrDefault(t.jobSeekerId(), Instant.MIN).isAfter(now))
          .limit(limit)
          .toList();
    }

    @Override
    public int recordFailure(JobSeekerId id, TaxonomyVersion v, IntFunction<Instant> at) {
      int n = attempts.merge(id, 1, Integer::sum);
      retryAt.put(id, at.apply(n));
      return n;
    }

    @Override
    public void delete(JobSeekerId id, TaxonomyVersion v) {
      rows.remove(id);
    }
  }

  private final Tasks tasks = new Tasks();
  private final AccountDeletionReconcilerTest.FakeBus bus =
      new AccountDeletionReconcilerTest.FakeBus();
  private final JobSeekerId poison = new JobSeekerId(UUID.randomUUID());

  private RetiredSkillFlagRunner runnerAt(Instant now) {
    return new RetiredSkillFlagRunner(tasks, bus, Clock.fixed(now, ZoneOffset.UTC));
  }

  private JobSeekerId task(JobSeekerId id) {
    tasks.addIfAbsent(
        new RetiredSkillTask(id, new TaxonomyVersion(7), Set.of(new SkillCode("COBOL")), T0));
    return id;
  }

  private void poisonThrows() {
    bus.answer =
        c -> {
          if (((FlagRetiredSkillsCommand) c).jobSeekerId().equals(poison)) {
            throw new IllegalStateException("boom");
          }
          return Result.success(null);
        };
  }

  @Test
  void failingTaskIsPostponedAndTheOthersAreDone() {
    task(poison);
    List<JobSeekerId> others = new ArrayList<>();
    for (int i = 0; i < RetiredSkillFlagRunner.BATCH + 3; i++) {
      others.add(task(new JobSeekerId(UUID.randomUUID())));
    }
    poisonThrows();

    runnerAt(T0).run();

    assertThat(tasks.rows.keySet()).containsExactly(poison);
    assertThat(tasks.attempts.get(poison)).isEqualTo(1);
    assertThat(tasks.retryAt.get(poison)).isEqualTo(T0.plus(Duration.ofMinutes(1)));
    assertThat(bus.sent).hasSize(others.size() + 1);
  }

  @Test
  void failureResultIsHandledLikeAnException() {
    task(poison);
    bus.answer = c -> Result.failure(Error.unavailable("X", "down"));
    runnerAt(T0).run();
    assertThat(bus.sent).hasSize(1);
    assertThat(tasks.attempts.get(poison)).isEqualTo(1);
  }

  @Test
  void postponedTaskWaitsForItsRetryTimeThenIsDroppedAfterMaxAttempts() {
    task(poison);
    poisonThrows();
    Instant now = T0;
    for (int i = 1; i < RetiredSkillFlagRunner.MAX_ATTEMPTS; i++) {
      runnerAt(now).run();
      assertThat(tasks.rows).containsKey(poison);
      int sends = bus.sent.size();
      runnerAt(tasks.retryAt.get(poison).minusMillis(1)).run();
      assertThat(bus.sent).hasSize(sends);
      now = tasks.retryAt.get(poison);
    }
    runnerAt(now).run();
    assertThat(tasks.rows).isEmpty();
    assertThat(tasks.attempts.get(poison)).isEqualTo(RetiredSkillFlagRunner.MAX_ATTEMPTS);
  }

  @Test
  void backoffDoublesFromOneMinuteUpToOneHour() {
    assertThat(RetiredSkillFlagRunner.backoff(1)).isEqualTo(Duration.ofMinutes(1));
    assertThat(RetiredSkillFlagRunner.backoff(2)).isEqualTo(Duration.ofMinutes(2));
    assertThat(RetiredSkillFlagRunner.backoff(6)).isEqualTo(Duration.ofMinutes(32));
    assertThat(RetiredSkillFlagRunner.backoff(7)).isEqualTo(Duration.ofHours(1));
    assertThat(RetiredSkillFlagRunner.backoff(30)).isEqualTo(Duration.ofHours(1));
  }

  @Test
  void repositoryDefaultsKeepTheOldContract() {
    RetiredSkillTaskRepository plain =
        new RetiredSkillTaskRepository() {
          @Override
          public void addIfAbsent(RetiredSkillTask task) {}

          @Override
          public List<RetiredSkillTask> findBatch(int limit) {
            return List.of();
          }

          @Override
          public void delete(JobSeekerId id, TaxonomyVersion v) {}
        };
    assertThat(plain.findDue(5, T0)).isEmpty();
    assertThat(plain.recordFailure(poison, new TaxonomyVersion(1), n -> T0)).isEqualTo(1);
  }

  @Test
  void runEndsWhenTheSameFailingTaskIsAlwaysDue() {
    Tasks stuck =
        new Tasks() {
          @Override
          public List<RetiredSkillTask> findDue(int limit, Instant now) {
            return findBatch(limit);
          }
        };
    stuck.addIfAbsent(
        new RetiredSkillTask(poison, new TaxonomyVersion(7), Set.of(new SkillCode("COBOL")), T0));
    bus.answer = c -> Result.failure(Error.unavailable("X", "down"));

    org.junit.jupiter.api.Assertions.assertTimeoutPreemptively(
        Duration.ofSeconds(5),
        () -> new RetiredSkillFlagRunner(stuck, bus, Clock.fixed(T0, ZoneOffset.UTC)).run());

    assertThat(bus.sent).hasSize(1);
    assertThat(stuck.attempts.get(poison)).isEqualTo(1);
  }
}
