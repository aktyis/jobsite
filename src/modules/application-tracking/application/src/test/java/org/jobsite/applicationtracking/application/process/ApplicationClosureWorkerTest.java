package org.jobsite.applicationtracking.application.process;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.jobsite.applicationtracking.application.command.CloseApplication;
import org.jobsite.applicationtracking.domain.model.Application;
import org.jobsite.applicationtracking.domain.model.ApplicationId;
import org.jobsite.applicationtracking.domain.model.ApplicationStatus;
import org.jobsite.applicationtracking.domain.model.ClosureReason;
import org.jobsite.applicationtracking.domain.model.PendingJobClosure;
import org.jobsite.applicationtracking.domain.repository.ApplicationReadRepository;
import org.jobsite.applicationtracking.domain.repository.PendingJobClosureRepository;
import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.application.CommandBus;
import org.jobsite.buildingblocks.application.MessageContext;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.IdGenerator;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.junit.jupiter.api.Test;

class ApplicationClosureWorkerTest {

  private final JobPostingId jobA = new JobPostingId(UUID.randomUUID());
  private final JobPostingId jobB = new JobPostingId(UUID.randomUUID());
  private final Map<JobPostingId, PendingJobClosure> items = new LinkedHashMap<>();
  private final Map<JobPostingId, List<ApplicationId>> open = new LinkedHashMap<>();
  private final List<CloseApplication> sent = new ArrayList<>();
  private final List<MessageContext> contexts = new ArrayList<>();
  private final List<Integer> limits = new ArrayList<>();
  private ApplicationId failing;
  private ApplicationId throwing;
  private boolean removeOnClose = true;

  private final CommandBus bus =
      new CommandBus() {
        @Override
        public <R> Result<R> send(Command<R> command) {
          throw new AssertionError("the worker must send with a system context");
        }

        @Override
        @SuppressWarnings("unchecked")
        public <R> Result<R> send(Command<R> command, MessageContext context) {
          CloseApplication close = (CloseApplication) command;
          sent.add(close);
          contexts.add(context);
          if (close.applicationId().equals(throwing)) {
            throw new IllegalStateException("boom");
          }
          if (close.applicationId().equals(failing)) {
            return (Result<R>) Result.failure(Error.invalidState("APPLICATION_TRACKING_X_Y", "no"));
          }
          if (removeOnClose) {
            open.values().forEach(l -> l.remove(close.applicationId()));
          }
          return (Result<R>) Result.success();
        }
      };

  private final PendingJobClosureRepository closures =
      new PendingJobClosureRepository() {
        @Override
        public void upsert(PendingJobClosure c) {
          items.put(c.jobPostingId(), c);
        }

        @Override
        public List<PendingJobClosure> findAll() {
          return List.copyOf(items.values());
        }

        @Override
        public void delete(JobPostingId id) {
          items.remove(id);
        }
      };

  private final ApplicationReadRepository reads =
      new ApplicationReadRepository() {
        @Override
        public List<Application> pageOfSeeker(JobSeekerId seeker, int offset, int limit) {
          throw new UnsupportedOperationException();
        }

        @Override
        public long countOfSeeker(JobSeekerId seeker) {
          throw new UnsupportedOperationException();
        }

        @Override
        public List<Application> pageForEmployer(
            EmployerId employer,
            JobPostingId job,
            ApplicationStatus status,
            int offset,
            int limit) {
          throw new UnsupportedOperationException();
        }

        @Override
        public long countForEmployer(
            EmployerId employer, JobPostingId job, ApplicationStatus status) {
          throw new UnsupportedOperationException();
        }

        @Override
        public List<ApplicationId> findOpenIdsByJob(JobPostingId job, int limit) {
          limits.add(limit);
          List<ApplicationId> all = open.getOrDefault(job, List.of());
          return List.copyOf(all.subList(0, Math.min(limit, all.size())));
        }
      };

  private final IdGenerator ids = UUID::randomUUID;

  private ApplicationClosureWorker worker(int batch) {
    return new ApplicationClosureWorker(bus, closures, reads, ids, batch);
  }

  private ApplicationId app(JobPostingId job) {
    ApplicationId id = new ApplicationId(UUID.randomUUID());
    open.computeIfAbsent(job, k -> new ArrayList<>()).add(id);
    return id;
  }

  private void pending(JobPostingId job, ClosureReason reason) {
    items.put(job, new PendingJobClosure(job, reason, Instant.parse("2026-01-01T00:00:00Z")));
  }

  @Test
  void aBatchPerTickThenTheItemIsDeletedWhenNothingIsOpen() {
    pending(jobA, ClosureReason.JOB_EXPIRED);
    ApplicationId a1 = app(jobA);
    ApplicationId a2 = app(jobA);
    ApplicationId a3 = app(jobA);

    worker(2).runOnce();
    assertThat(sent).extracting(CloseApplication::applicationId).containsExactly(a1, a2);
    assertThat(items).containsKey(jobA);

    worker(2).runOnce();
    assertThat(sent).extracting(CloseApplication::applicationId).containsExactly(a1, a2, a3);
    assertThat(items).containsKey(jobA);

    worker(2).runOnce();
    assertThat(items).isEmpty();
    assertThat(sent).hasSize(3);
    assertThat(sent).allMatch(c -> c.reason() == ClosureReason.JOB_EXPIRED);
    assertThat(limits).containsOnly(2);
  }

  @Test
  void everyCloseGetsItsOwnSystemContextWithoutCausation() {
    pending(jobA, ClosureReason.JOB_SUSPENDED);
    app(jobA);
    app(jobA);

    worker(10).runOnce();

    assertThat(contexts).hasSize(2);
    assertThat(contexts.get(0).correlationId()).isNotEqualTo(contexts.get(1).correlationId());
    assertThat(contexts).allMatch(c -> c.causationId() == null);
  }

  @Test
  void aFailingApplicationNeitherStopsTheOthersNorDeletesTheItem() {
    pending(jobA, ClosureReason.JOB_EXPIRED);
    pending(jobB, ClosureReason.JOB_EXPIRED);
    ApplicationId bad = app(jobA);
    ApplicationId good = app(jobA);
    ApplicationId other = app(jobB);
    failing = bad;

    worker(10).runOnce();
    worker(10).runOnce();

    assertThat(sent).extracting(CloseApplication::applicationId).contains(bad, good, other);
    assertThat(items).containsKeys(jobA);
    assertThat(open.get(jobA)).containsExactly(bad);
    assertThat(items).doesNotContainKey(jobB);
  }

  @Test
  void anExceptionIsCaughtPerApplication() {
    pending(jobA, ClosureReason.JOB_EXPIRED);
    ApplicationId bad = app(jobA);
    ApplicationId good = app(jobA);
    throwing = bad;

    worker(10).runOnce();

    assertThat(sent).extracting(CloseApplication::applicationId).containsExactly(bad, good);
    assertThat(items).containsKey(jobA);
  }

  @Test
  void aJobWithNothingOpenIsDroppedAtOnce() {
    pending(jobA, ClosureReason.JOB_EXPIRED);

    worker(5).runOnce();

    assertThat(items).isEmpty();
    assertThat(sent).isEmpty();
  }

  @Test
  void anItemWhoseApplicationsStayOpenIsKept() {
    removeOnClose = false;
    pending(jobA, ClosureReason.JOB_EXPIRED);
    app(jobA);

    worker(5).runOnce();
    worker(5).runOnce();

    assertThat(items).containsKey(jobA);
    assertThat(sent).hasSize(2);
  }

  @Test
  void theBatchMustBePositive() {
    assertThatThrownBy(() -> worker(0)).isInstanceOf(IllegalArgumentException.class);
  }

  /** Stands in for Spring's exception of the same name; the worker matches by simple name. */
  static class OptimisticLockingFailureException extends RuntimeException {}

  static class DerivedLockLoss extends OptimisticLockingFailureException {}

  @Test
  void aLostVersionRaceIsRecognisedAndOtherErrorsAreNot() {
    assertThat(ApplicationClosureWorker.isLostRace(new OptimisticLockingFailureException()))
        .isTrue();
    assertThat(ApplicationClosureWorker.isLostRace(new DerivedLockLoss())).isTrue();
    assertThat(ApplicationClosureWorker.isLostRace(new IllegalStateException())).isFalse();
  }
}
