package org.jobsite.jobseekerprofile.application.process;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.jobseekerprofile.application.process.DeletionSagaTest.POLICY;
import static org.jobsite.jobseekerprofile.application.process.DeletionSagaTest.T0;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.jobseekerprofile.contracts.events.AccountDeletionRequested;
import org.jobsite.jobseekerprofile.domain.model.deletion.AccountDeletion;
import org.jobsite.jobseekerprofile.domain.model.deletion.AccountDeletionState;
import org.jobsite.jobseekerprofile.domain.model.deletion.DeletionContext;
import org.junit.jupiter.api.Test;

/** SAGA-AD-3: stall at the ack deadline, re-publish #8 every 24 h, escalate at 7 days. */
class ReconcileAccountDeletionHandlerTest {

  /** A clock the test moves. */
  static final class TestClock extends Clock {
    Instant now = T0;

    @Override
    public ZoneId getZone() {
      return ZoneOffset.UTC;
    }

    @Override
    public Clock withZone(ZoneId zone) {
      return this;
    }

    @Override
    public Instant instant() {
      return now;
    }
  }

  /** Counts metric calls. */
  static final class CountingMetrics implements DeletionMetrics {
    long stalled;
    int escalations;

    @Override
    public void recordStalledProcesses(long count) {
      stalled = count;
    }

    @Override
    public void recordEscalation() {
      escalations++;
    }
  }

  private final InMemoryDeletions deletions = new InMemoryDeletions();
  private final ListPublisher events = new ListPublisher();
  private final CountingMetrics metrics = new CountingMetrics();
  private final TestClock clock = new TestClock();
  private final ReconcileAccountDeletionHandler handler =
      new ReconcileAccountDeletionHandler(deletions, POLICY, events, clock);
  private final JobSeekerId id = new JobSeekerId(UUID.randomUUID());

  private AccountDeletion started() {
    AccountDeletion d = AccountDeletion.start(id, T0, POLICY, UUID.randomUUID(), UUID.randomUUID());
    d.acknowledge(DeletionContext.CVA, T0, UUID.randomUUID(), T0);
    deletions.rows.put(id, d);
    return d;
  }

  private ReconcileOutcome runAt(Instant at) {
    clock.now = at;
    var r = handler.handle(new ReconcileAccountDeletionCommand(id));
    assertThat(r.isSuccess()).isTrue();
    if (r.value().escalated()) {
      metrics.recordEscalation();
    }
    return r.value();
  }

  @Test
  void nothingHappensBeforeTheAckDeadline() {
    started();
    assertThat(runAt(T0.plus(Duration.ofDays(3)).minusMillis(1)).changed()).isFalse();
    assertThat(deletions.saves).isZero();
    assertThat(events.events).isEmpty();
    assertThat(deletions.rows.get(id).state()).isEqualTo(AccountDeletionState.IN_PROGRESS);
  }

  @Test
  void stallsAtTheDeadlineAndRepublishesTheOriginalRequest() {
    started();
    Instant deadline = T0.plus(Duration.ofDays(3));
    ReconcileOutcome o = runAt(deadline);
    assertThat(o.stalled()).isTrue();
    assertThat(o.republished()).isTrue();
    assertThat(o.escalated()).isFalse();
    assertThat(o.retryCount()).isEqualTo(1);
    assertThat(o.deadlineAt()).isEqualTo(deadline);
    assertThat(o.missing())
        .containsExactly(
            DeletionContext.MR,
            DeletionContext.JD,
            DeletionContext.ACT,
            DeletionContext.APP,
            DeletionContext.IAM,
            DeletionContext.DLS);

    AccountDeletion d = deletions.rows.get(id);
    assertThat(deletions.saves).isEqualTo(1);
    assertThat(d.state()).isEqualTo(AccountDeletionState.STALLED);
    assertThat(d.retryCount()).isEqualTo(1);
    assertThat(d.lastRetryAt()).isEqualTo(deadline);
    assertThat(events.of(AccountDeletionRequested.class))
        .singleElement()
        .satisfies(e -> assertThat(e.requestedAt()).isEqualTo(T0));

    assertThat(runAt(deadline.plus(Duration.ofHours(23))).changed()).isFalse();
    assertThat(events.events).hasSize(1);

    runAt(deadline.plus(Duration.ofHours(24)));
    assertThat(events.events).hasSize(2);
    assertThat(deletions.rows.get(id).retryCount()).isEqualTo(2);
    assertThat(metrics.escalations).isZero();
  }

  @Test
  void escalatesOnceAtSevenDaysBeforeTheLegalDeadline() {
    started();
    Instant escalation = T0.plus(Duration.ofDays(7));
    runAt(escalation.minusMillis(1));
    assertThat(metrics.escalations).isZero();

    int saves = deletions.saves;
    ReconcileOutcome o = runAt(escalation);
    assertThat(o.escalated()).isTrue();
    assertThat(deletions.saves).isEqualTo(saves + 1);
    assertThat(o.legalDeadlineAt()).isEqualTo(T0.plus(Duration.ofDays(30)));
    AccountDeletion d = deletions.rows.get(id);
    assertThat(metrics.escalations).isEqualTo(1);
    assertThat(d.escalatedAt()).isEqualTo(escalation);
    assertThat(d.legalDeadlineAt(POLICY)).isEqualTo(T0.plus(Duration.ofDays(30)));
    assertThat(d.escalatedAt()).isBefore(d.legalDeadlineAt(POLICY));

    runAt(escalation.plus(Duration.ofDays(1)));
    assertThat(metrics.escalations).isEqualTo(1);
  }

  @Test
  void unknownOrCompletedProcessIsLeftAlone() {
    assertThat(runAt(T0.plus(Duration.ofDays(10)))).isEqualTo(ReconcileOutcome.none());
    assertThat(deletions.saves).isZero();

    AccountDeletion d = started();
    for (DeletionContext c : DeletionContext.values()) {
      d.acknowledge(c, T0, UUID.randomUUID(), T0);
    }
    runAt(T0.plus(Duration.ofDays(10)));
    assertThat(deletions.saves).isZero();
    assertThat(events.events).isEmpty();
    assertThat(metrics.escalations).isZero();
  }
}
