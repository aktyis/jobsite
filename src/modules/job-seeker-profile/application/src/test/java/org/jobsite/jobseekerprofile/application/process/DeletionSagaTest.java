package org.jobsite.jobseekerprofile.application.process;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.contracts.IntegrationEvent;
import org.jobsite.buildingblocks.domain.ErrorKind;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.jobseekerprofile.contracts.events.AccountDeletionCompleted;
import org.jobsite.jobseekerprofile.contracts.events.AccountDeletionRequested;
import org.jobsite.jobseekerprofile.contracts.events.PurgeContext;
import org.jobsite.jobseekerprofile.contracts.events.SeekerDataPurged;
import org.jobsite.jobseekerprofile.domain.model.deletion.AccountDeletion;
import org.jobsite.jobseekerprofile.domain.model.deletion.AccountDeletionState;
import org.jobsite.jobseekerprofile.domain.model.deletion.AccountDeletionTimeoutPolicy;
import org.junit.jupiter.api.Test;

/** SAGA-AD-1/2: start, acks, completion, through the two event handlers. */
class DeletionSagaTest {

  static final Instant T0 = Instant.parse("2026-03-01T10:00:00Z");
  static final AccountDeletionTimeoutPolicy POLICY =
      new AccountDeletionTimeoutPolicy(
          Duration.ofHours(72), Duration.ofHours(24), Duration.ofDays(7), Duration.ofDays(30));

  private final InMemoryDeletions deletions = new InMemoryDeletions();
  private final ListPublisher events = new ListPublisher();
  private final Clock clock = Clock.fixed(T0.plusSeconds(60), ZoneOffset.UTC);
  private final OnAccountDeletionRequested start =
      new OnAccountDeletionRequested(deletions, POLICY);
  private final OnSeekerDataPurged ack = new OnSeekerDataPurged(deletions, events, clock);
  private final JobSeekerId id = new JobSeekerId(UUID.randomUUID());

  static <E extends IntegrationEvent> EventEnvelope<E> envelope(JobSeekerId id, E payload) {
    return new EventEnvelope<>(
        UUID.randomUUID(),
        payload.getClass().getSimpleName(),
        1,
        T0,
        "JobSeeker",
        id.value().toString(),
        UUID.randomUUID(),
        null,
        payload);
  }

  private Result<Void> ack(PurgeContext context) {
    return ack.handle(envelope(id, new SeekerDataPurged(id, context, T0)));
  }

  private AccountDeletion process() {
    return deletions.findById(id).orElseThrow();
  }

  @Test
  void startRecordsTheOriginOfTheRequest() {
    EventEnvelope<AccountDeletionRequested> e = envelope(id, new AccountDeletionRequested(id, T0));
    assertThat(start.handle(e).isSuccess()).isTrue();
    assertThat(process().state()).isEqualTo(AccountDeletionState.STARTED);
    assertThat(process().requestedAt()).isEqualTo(T0);
    assertThat(process().deadlineAt()).isEqualTo(T0.plus(Duration.ofDays(3)));
    assertThat(process().originEventId()).isEqualTo(e.eventId());
    assertThat(process().originCorrelationId()).isEqualTo(e.correlationId());
  }

  @Test
  void republishedRequestNeverResetsTheProcess() {
    start.handle(envelope(id, new AccountDeletionRequested(id, T0)));
    ack(PurgeContext.CVA);
    ack(PurgeContext.IAM);
    AccountDeletion before = process();
    UUID origin = before.originEventId();
    int saves = deletions.saves;

    Result<Void> r =
        start.handle(envelope(id, new AccountDeletionRequested(id, T0.plus(Duration.ofDays(5)))));

    assertThat(r.isSuccess()).isTrue();
    assertThat(deletions.saves).isEqualTo(saves);
    assertThat(process().state()).isEqualTo(AccountDeletionState.IN_PROGRESS);
    assertThat(process().requestedAt()).isEqualTo(T0);
    assertThat(process().originEventId()).isEqualTo(origin);
    assertThat(process().acknowledgedContexts()).hasSize(2);
  }

  @Test
  void ackBeforeTheProcessExistsIsRetriedNotRejected() {
    Result<Void> r = ack(PurgeContext.CVA);
    assertThat(r.isFailure()).isTrue();
    assertThat(r.error().kind()).isEqualTo(ErrorKind.UNAVAILABLE);
    assertThat(deletions.rows).isEmpty();
  }

  @Test
  void duplicateAndOutOfOrderAcksCompleteExactlyOnce() {
    start.handle(envelope(id, new AccountDeletionRequested(id, T0)));
    PurgeContext[] all = PurgeContext.values();
    for (int i = all.length - 1; i >= 0; i--) {
      assertThat(ack(all[i]).isSuccess()).isTrue();
      assertThat(ack(all[i]).isSuccess()).isTrue();
    }
    assertThat(ack(PurgeContext.DLS).isSuccess()).isTrue();

    assertThat(process().state()).isEqualTo(AccountDeletionState.COMPLETED);
    assertThat(process().acks()).hasSize(all.length);
    assertThat(events.of(AccountDeletionCompleted.class))
        .singleElement()
        .satisfies(c -> {
          assertThat(c.jobSeekerId()).isEqualTo(id);
          assertThat(c.requestedAt()).isEqualTo(T0);
          assertThat(c.completedAt()).isEqualTo(clock.instant());
        });
  }

  @Test
  void duplicateAckWritesNothing() {
    start.handle(envelope(id, new AccountDeletionRequested(id, T0)));
    ack(PurgeContext.MR);
    int saves = deletions.saves;
    ack(PurgeContext.MR);
    assertThat(deletions.saves).isEqualTo(saves);
    assertThat(events.events).isEmpty();
  }

  @Test
  void handlerNamesAreStable() {
    assertThat(start.name()).isEqualTo("job-seeker-profile.AccountDeletionStartHandler");
    assertThat(ack.name()).isEqualTo("job-seeker-profile.AccountDeletionAckHandler");
    assertThat(start.eventType()).isEqualTo(AccountDeletionRequested.class);
    assertThat(ack.eventType()).isEqualTo(SeekerDataPurged.class);
  }

  @Test
  void everyRecordedAckIsSaved() {
    start.handle(envelope(id, new AccountDeletionRequested(id, T0)));
    int saves = deletions.saves;
    ack(PurgeContext.CVA);
    assertThat(deletions.saves).isEqualTo(saves + 1);
    ack(PurgeContext.MR);
    assertThat(deletions.saves).isEqualTo(saves + 2);
  }
}
