package org.jobsite.jobseekerprofile.application.process;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.jobseekerprofile.application.process.DeletionSagaTest.POLICY;
import static org.jobsite.jobseekerprofile.application.process.DeletionSagaTest.T0;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.application.CommandBus;
import org.jobsite.buildingblocks.application.MessageContext;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.jobseekerprofile.application.command.InMemorySeekers;
import org.jobsite.jobseekerprofile.application.command.MarkJobSeekerDeletedCommand;
import org.jobsite.jobseekerprofile.application.command.TestSeekers;
import org.jobsite.jobseekerprofile.domain.model.JobSeeker;
import org.jobsite.jobseekerprofile.domain.model.deletion.AccountDeletion;
import org.jobsite.jobseekerprofile.domain.model.deletion.AccountDeletionRef;
import org.jobsite.jobseekerprofile.domain.model.deletion.DeletionContext;
import org.junit.jupiter.api.Test;

/** S1, S4, S5: what the reconciler loads, sends and signals. */
class AccountDeletionReconcilerTest {

  /** Records every send and answers with {@link #answer}. */
  static final class FakeBus implements CommandBus {
    final List<Command<?>> sent = new ArrayList<>();
    final List<MessageContext> contexts = new ArrayList<>();
    Function<Command<?>, Result<?>> answer = c -> Result.success(null);

    @Override
    public <R> Result<R> send(Command<R> command) {
      return send(command, null);
    }

    @Override
    @SuppressWarnings("unchecked")
    public <R> Result<R> send(Command<R> command, MessageContext context) {
      sent.add(command);
      contexts.add(context);
      return (Result<R>) answer.apply(command);
    }
  }

  private final InMemoryDeletions deletions = new InMemoryDeletions();
  private final InMemorySeekers seekers = new InMemorySeekers();
  private final ReconcileAccountDeletionHandlerTest.CountingMetrics metrics =
      new ReconcileAccountDeletionHandlerTest.CountingMetrics();
  private final FakeBus bus = new FakeBus();
  private final AccountDeletionReconciler reconciler =
      new AccountDeletionReconciler(deletions, seekers, metrics, bus);

  private AccountDeletion process(JobSeekerId id) {
    AccountDeletion d = AccountDeletion.start(id, T0, POLICY, UUID.randomUUID(), UUID.randomUUID());
    deletions.rows.put(id, d);
    return d;
  }

  private static void complete(AccountDeletion d) {
    for (DeletionContext c : DeletionContext.values()) {
      d.acknowledge(c, T0, UUID.randomUUID(), T0);
    }
  }

  private static ReconcileOutcome escalated() {
    return new ReconcileOutcome(false, false, true, 0, T0, T0, Set.of(DeletionContext.MR));
  }

  @Test
  void openProcessesAreReconciledUnderTheirOriginContext() {
    AccountDeletion d = process(new JobSeekerId(UUID.randomUUID()));
    bus.answer = c -> Result.success(ReconcileOutcome.none());

    reconciler.run();

    assertThat(bus.sent)
        .singleElement()
        .isEqualTo(new ReconcileAccountDeletionCommand(d.jobSeekerId()));
    assertThat(bus.contexts.get(0).correlationId()).isEqualTo(d.originCorrelationId());
    assertThat(bus.contexts.get(0).causationId()).isEqualTo(d.originEventId());
    assertThat(metrics.stalled).isZero();
  }

  @Test
  void escalationIsCountedOnlyAfterTheCommandCommitted() {
    process(new JobSeekerId(UUID.randomUUID()));
    bus.answer = c -> Result.success(escalated());
    reconciler.run();
    assertThat(metrics.escalations).isEqualTo(1);
  }

  @Test
  void rolledBackOrThrowingStepSignalsNothingAndTheRunGoesOn() {
    JobSeekerId a = new JobSeekerId(new UUID(0, 1));
    JobSeekerId b = new JobSeekerId(new UUID(0, 2));
    process(a);
    process(b);
    bus.answer =
        c -> {
          if (((ReconcileAccountDeletionCommand) c).jobSeekerId().equals(a)) {
            throw new IllegalStateException("db down");
          }
          return Result.failure(Error.unavailable("X", "rolled back"));
        };

    reconciler.run();

    assertThat(bus.sent).hasSize(2);
    assertThat(metrics.escalations).isZero();
  }

  @Test
  void completedProcessesAreNotTouchedUnlessTheSeekerStillAwaitsThePurge() {
    JobSeeker done = TestSeekers.active();
    done.requestDeletion(true);
    done.markDeleted(T0);
    seekers.add(done);
    complete(process(done.id()));

    JobSeeker waiting = TestSeekers.active();
    waiting.requestDeletion(true);
    seekers.add(waiting);
    complete(process(waiting.id()));

    reconciler.run();

    assertThat(bus.sent).containsExactly(new MarkJobSeekerDeletedCommand(waiting.id()));
  }

  @Test
  void snapshotReadsEveryKeysetPageBeforeSending() {
    List<JobSeekerId> ids = new ArrayList<>();
    for (int i = 0; i < AccountDeletionReconciler.PAGE * 2 + 5; i++) {
      ids.add(new JobSeekerId(new UUID(0, i + 1)));
    }
    List<JobSeekerId> afters = new ArrayList<>();
    List<AccountDeletionRef> all =
        AccountDeletionReconciler.snapshot((after, limit) -> {
          afters.add(after);
          return ids.stream()
              .filter(id -> after == null || id.value().compareTo(after.value()) > 0)
              .limit(limit)
              .map(id -> new AccountDeletionRef(id, UUID.randomUUID(), UUID.randomUUID()))
              .toList();
        });
    assertThat(all).extracting(AccountDeletionRef::jobSeekerId).containsExactlyElementsOf(ids);
    assertThat(afters)
        .containsExactly(
            null,
            ids.get(AccountDeletionReconciler.PAGE - 1),
            ids.get(AccountDeletionReconciler.PAGE * 2 - 1));
  }

  @Test
  void repositoryKeysetDefaultsSkipCompletedAndRespectTheCursor() {
    JobSeekerId low = new JobSeekerId(new UUID(0, 1));
    JobSeekerId high = new JobSeekerId(new UUID(0, 2));
    process(high);
    process(low);
    complete(process(new JobSeekerId(new UUID(0, 3))));

    assertThat(deletions.findOpen(null, 10))
        .extracting(AccountDeletionRef::jobSeekerId)
        .containsExactly(low, high);
    assertThat(deletions.findOpen(low, 10))
        .extracting(AccountDeletionRef::jobSeekerId)
        .containsExactly(high);
    assertThat(deletions.findOpen(null, 1)).hasSize(1);
    assertThat(deletions.findCompletedAwaitingPurge(null, 10)).hasSize(1);
  }
}
