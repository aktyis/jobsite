package org.jobsite.employer.integration;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import org.jobsite.employer.application.command.RecordAutoCheckResultCommand;
import org.jobsite.employer.domain.model.CheckOutcome;
import org.jobsite.employer.domain.model.RegistryCheckResult;
import org.jobsite.employer.domain.model.VerificationRequestId;
import org.jobsite.employer.domain.model.VerificationState;
import org.jobsite.employer.integration.support.EmployerIntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Slice S8 (SAGA) — VerificationStatusReconciler on PostgreSQL with a MutableClock (SAGA-EV-4). */
class ReconcilerIT extends EmployerIntegrationTest {

  @Test
  @DisplayName(
      "T-SAGA-EmployerVerification-05 AC-BC05-37 request VERIFIED but the sync was lost: the reconciler aligns the employer (VERIFIED, AUTO, verified_at = clock, last applied request), one #21a; a second run adds nothing")
  void reconcilerAlignsLostSync() {
    Registered r = registerActive(newCompanyId());
    VerificationRequestId id = new VerificationRequestId(latestRequestId(r.employerId()));
    RegistryCheckResult allMatch =
        new RegistryCheckResult(
            CheckOutcome.MATCH, CheckOutcome.MATCH, CheckOutcome.MATCH, clock.instant());
    assertThat(assertSuccess(commands.send(new RecordAutoCheckResultCommand(id, allMatch))))
        .isEqualTo(VerificationState.VERIFIED);
    assertThat(employerColumn(r.employerId(), "verification_status")).isEqualTo("PENDING");

    clock.advance(Duration.ofMinutes(5));
    Instant at = clock.instant();
    reconciler.run();
    reconciler.run();

    assertThat(employerColumn(r.employerId(), "verification_status")).isEqualTo("VERIFIED");
    assertThat(employerColumn(r.employerId(), "verification_method")).isEqualTo("AUTO");
    assertThat(
            jdbc.sql("SELECT verified_at FROM employer.employer WHERE id = :id")
                .param("id", r.employerId().value())
                .query(OffsetDateTime.class)
                .single()
                .toInstant())
        .isEqualTo(at.truncatedTo(ChronoUnit.MICROS));
    assertThat(employerColumn(r.employerId(), "last_applied_verification_request_id"))
        .isEqualTo(id.value());
    assertThat(outboxCount("EmployerVerified", r.employerId())).isOne();
  }

  @Test
  @DisplayName(
      "AC-BC05-38 an aligned MANUAL_REVIEW employer is left alone by the reconciler 30 days later: no decision, no event")
  void manualReviewUntouched() {
    Registered r = registerManualReview(newCompanyId());
    long outboxBefore =
        count(
            "SELECT count(*) FROM employer.outbox WHERE aggregate_id = ?",
            r.employerId().value().toString());

    clock.advance(Duration.ofDays(30));
    reconciler.run();
    worker.runOnce();

    assertThat(requestState(r.employerId())).isEqualTo("MANUAL_REVIEW");
    assertThat(employerColumn(r.employerId(), "verification_status")).isEqualTo("PENDING");
    assertThat(
            count(
                "SELECT count(*) FROM employer.outbox WHERE aggregate_id = ?",
                r.employerId().value().toString()))
        .isEqualTo(outboxBefore);
  }
}
