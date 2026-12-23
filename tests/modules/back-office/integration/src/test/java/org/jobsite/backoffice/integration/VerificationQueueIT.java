package org.jobsite.backoffice.integration;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jobsite.backoffice.integration.support.BackOfficeIntegrationTest;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.employer.contracts.api.EmployerVerificationReader;
import org.jobsite.employer.contracts.events.EmployerVerificationFailed;
import org.jobsite.employer.contracts.events.EmployerVerified;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * The verification queue projection through the kernel inbox: T-BC14-I05 (dedupe), the stale-#21b
 * guard A47 and the age monitor on SQL (A42 on the real repository).
 */
class VerificationQueueIT extends BackOfficeIntegrationTest {

  private long queueRows(UUID employer) {
    return count(
        "SELECT count(*) FROM back_office.verification_queue_entry WHERE employer_id = ?",
        employer);
  }

  private void insertQueued(UUID employer, Instant enqueuedAt) {
    jdbc.sql(
            "INSERT INTO back_office.verification_queue_entry (employer_id, reason, state,"
                + " enqueued_at) VALUES (?, 'seeded', 'PENDING', ?)")
        .param(1, employer)
        .param(2, Timestamp.from(enqueuedAt))
        .update();
  }

  @Test
  @DisplayName(
      "T-BC14-I05 AC-BC14-01 the same #21b delivered twice through the inbox gives one queue row (state PENDING, reason, enqueued_at = the envelope time) and one PROCESSED inbox row; a second #21b envelope for the same employer still leaves one row")
  void failedVerificationIsQueuedOnce() {
    UUID employer = UUID.randomUUID();
    Instant occurred = clock.instant().minus(Duration.ofHours(2));
    EventEnvelope<EmployerVerificationFailed> envelope =
        envelopeAt(
            occurred,
            new EmployerVerificationFailed(new EmployerId(employer), "registry mismatch"));

    deliverAndWait(EMPLOYER, envelope, ON_VERIFICATION_FAILED);
    deliver(EMPLOYER, envelope);
    deliverAndWait(
        EMPLOYER,
        envelopeAt(
            occurred.plusSeconds(5),
            new EmployerVerificationFailed(new EmployerId(employer), "again")),
        ON_VERIFICATION_FAILED);

    assertThat(queueRows(employer)).isOne();
    Map<String, Object> entry =
        row(
            "SELECT state, reason, enqueued_at FROM back_office.verification_queue_entry WHERE employer_id = ?",
            employer);
    assertThat(entry.get("state")).isEqualTo("PENDING");
    assertThat(entry.get("reason")).isEqualTo("registry mismatch");
    assertThat(((Timestamp) entry.get("enqueued_at")).toInstant()).isEqualTo(occurred);
    assertThat(
            count(
                "SELECT count(*) FROM back_office.inbox WHERE event_id = ? AND handler_name = ?",
                envelope.eventId(),
                ON_VERIFICATION_FAILED))
        .isOne();
    assertThat(inboxStatus(envelope, ON_VERIFICATION_FAILED)).isEqualTo("PROCESSED");
  }

  @Test
  @DisplayName(
      "T-BC14-I05 AC-BC14-01 #21a removes the employer from the queue; #21a for an employer that is not queued is processed without effect")
  void verifiedRemovesTheRow() {
    UUID employer = UUID.randomUUID();
    insertQueued(employer, clock.instant().minus(Duration.ofHours(1)));

    deliverAndWait(
        EMPLOYER,
        envelope(new EmployerVerified(new EmployerId(employer), "MANUAL", clock.instant())),
        ON_VERIFIED);
    EventEnvelope<EmployerVerified> again =
        envelope(new EmployerVerified(new EmployerId(employer), "MANUAL", clock.instant()));
    deliverAndWait(EMPLOYER, again, ON_VERIFIED);

    assertThat(queueRows(employer)).isZero();
    assertThat(inboxStatus(again, ON_VERIFIED)).isEqualTo("PROCESSED");
  }

  @Test
  @DisplayName(
      "T-BC14-A47 Q-BC14-P08 a #21b for an employer BC-05 reports no open case for is processed and queues nothing; the open case is asked for the right employer")
  void staleFailureQueuesNothing() {
    UUID employer = UUID.randomUUID();
    owners.on(EmployerVerificationReader.class, "findOpenCase", a -> Optional.empty());
    EventEnvelope<EmployerVerificationFailed> envelope =
        envelope(new EmployerVerificationFailed(new EmployerId(employer), "late"));

    deliverAndWait(EMPLOYER, envelope, ON_VERIFICATION_FAILED);

    assertThat(queueRows(employer)).isZero();
    assertThat(owners.calls(EmployerVerificationReader.class, "findOpenCase")).hasSize(1);
    assertThat(owners.calls(EmployerVerificationReader.class, "findOpenCase").get(0).args())
        .containsExactly(new EmployerId(employer));
  }

  @Test
  @DisplayName(
      "T-BC14-A47 when BC-05 is down (an exception) the #21b is not lost: the inbox row is not PROCESSED, nothing is queued; after recovery and a clock step past the retry time the event is queued")
  void unavailableOwnerIsRetried() {
    UUID employer = UUID.randomUUID();
    owners.on(
        EmployerVerificationReader.class,
        "findOpenCase",
        a -> {
          throw new IllegalStateException("BC-05 down");
        });
    EventEnvelope<EmployerVerificationFailed> envelope =
        envelope(new EmployerVerificationFailed(new EmployerId(employer), "late"));

    deliver(EMPLOYER, envelope);
    await(Duration.ofSeconds(30))
        .until(() -> "FAILED".equals(inboxStatus(envelope, ON_VERIFICATION_FAILED)));
    assertThat(queueRows(employer)).isZero();

    owners.reset();
    clock.advance(Duration.ofHours(2));
    await(Duration.ofSeconds(30))
        .until(() -> "PROCESSED".equals(inboxStatus(envelope, ON_VERIFICATION_FAILED)));

    assertThat(queueRows(employer)).isOne();
  }

  @Test
  @DisplayName(
      "T-BC14-A42 INV-BC14-15 on PostgreSQL the monitor marks an entry 30 days old as warned exactly once (sla_warned_at set, unchanged by the next run) and leaves an entry of one hour ago unmarked; it never changes the state of a case")
  void monitorWarnsOnceInSql() {
    UUID old = UUID.randomUUID();
    UUID fresh = UUID.randomUUID();
    insertQueued(old, clock.instant().minus(Duration.ofDays(30)));
    insertQueued(fresh, clock.instant().minus(Duration.ofHours(1)));

    monitor.run();
    Timestamp firstMark =
        (Timestamp)
            row(
                    "SELECT sla_warned_at FROM back_office.verification_queue_entry WHERE employer_id = ?",
                    old)
                .get("sla_warned_at");
    clock.advance(Duration.ofMinutes(15));
    monitor.run();

    assertThat(firstMark).isNotNull();
    assertThat(
            row(
                    "SELECT sla_warned_at FROM back_office.verification_queue_entry WHERE employer_id = ?",
                    old)
                .get("sla_warned_at"))
        .isEqualTo(firstMark);
    assertThat(
            row(
                    "SELECT sla_warned_at FROM back_office.verification_queue_entry WHERE employer_id = ?",
                    fresh)
                .get("sla_warned_at"))
        .isNull();
    assertThat(
            row(
                "SELECT state FROM back_office.verification_queue_entry WHERE employer_id = ?",
                old))
        .containsEntry("state", "PENDING");
  }
}
