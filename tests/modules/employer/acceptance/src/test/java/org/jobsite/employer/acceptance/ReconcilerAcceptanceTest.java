package org.jobsite.employer.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.employer.acceptance.support.ResultAssertions.assertSuccess;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.jobsite.buildingblocks.contracts.IntegrationEvent;
import org.jobsite.employer.acceptance.support.EmployerHarness;
import org.jobsite.employer.acceptance.support.EmployerHarness.Registered;
import org.jobsite.employer.acceptance.support.LogCapture;
import org.jobsite.employer.application.command.RecordAutoCheckResultCommand;
import org.jobsite.employer.contracts.events.EmployerVerified;
import org.jobsite.employer.domain.model.CheckOutcome;
import org.jobsite.employer.domain.model.RegistryCheckResult;
import org.jobsite.employer.domain.model.VerificationMethod;
import org.jobsite.employer.domain.model.VerificationRequestId;
import org.jobsite.employer.domain.model.VerificationState;
import org.jobsite.employer.domain.model.VerificationStatus;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Slice S8 (SAGA) — VerificationStatusReconciler (SAGA-EV-4), deferred alignment of a non-active
 * employer (Q-BC05-P08) and no automatic decision in manual review (AC-38, Q-SAGA-05).
 */
@Tag("BC-05")
class ReconcilerAcceptanceTest {

  private final EmployerHarness h = new EmployerHarness();

  /**
   * The worker recorded an all-MATCH result and crashed before SyncEmployerVerificationStatus: the
   * request is VERIFIED, the employer still PENDING.
   */
  private Registered givenVerifiedRequestNotSynced(String companyId) {
    Registered r = h.givenOpenRequest(companyId);
    VerificationRequestId id =
        new VerificationRequestId(h.openCase(r.employerId()).verificationRequestId());
    RegistryCheckResult allMatch =
        new RegistryCheckResult(
            CheckOutcome.MATCH, CheckOutcome.MATCH, CheckOutcome.MATCH, h.clock.instant());
    assertThat(assertSuccess(h.bus.send(new RecordAutoCheckResultCommand(id, allMatch))))
        .isEqualTo(VerificationState.VERIFIED);
    assertThat(h.employer(r.employerId()).verificationStatus())
        .isEqualTo(VerificationStatus.PENDING);
    assertThat(h.events(EmployerVerified.class, r.employerId())).isEmpty();
    return r;
  }

  @Test
  @DisplayName(
      "T-BC05-A30 T-SAGA-EmployerVerification-05 AC-BC05-37 AC-BC05-35 request VERIFIED, employer still PENDING (crash before the sync): reconciler run twice -> employer VERIFIED AUTO, one #21a in total")
  void reconcilerRepairsLostSync() {
    Registered r = givenVerifiedRequestNotSynced("C-1001");
    h.clock.advance(Duration.ofMinutes(5));
    Instant at = h.clock.instant();

    h.reconciler.run();
    h.reconciler.run();

    assertThat(h.employer(r.employerId()).verificationStatus())
        .isEqualTo(VerificationStatus.VERIFIED);
    assertThat(h.employer(r.employerId()).verificationMethod()).isEqualTo(VerificationMethod.AUTO);
    assertThat(h.events(EmployerVerified.class, r.employerId()))
        .containsExactly(new EmployerVerified(r.employerId(), "AUTO", at));
  }

  @Test
  @DisplayName(
      "T-BC05-A31 AC-BC05-37 Q-BC05-P17 the sync fails 3 times for employer E (store unreachable): exactly one WARN naming E after the 3rd failed run, none before; the other employer is still aligned in the first run")
  void warnAfterThreeFailures() {
    Registered e = givenVerifiedRequestNotSynced("C-2001");
    Registered other = givenVerifiedRequestNotSynced("C-2002");
    String eId = e.employerId().value().toString();
    h.employers.unreachable(e.employerId());

    try (LogCapture logs = new LogCapture()) {
      h.reconciler.run();
      assertThat(h.employer(other.employerId()).verificationStatus())
          .isEqualTo(VerificationStatus.VERIFIED);
      h.reconciler.run();
      assertThat(logs.warningsContaining(eId)).as("no WARN before the 3rd failure").isEmpty();

      h.reconciler.run();

      assertThat(logs.warningsContaining(eId)).hasSize(1);
      assertThat(logs.warningsContaining(other.employerId().value().toString())).isEmpty();
    }
    assertThat(h.employer(e.employerId()).verificationStatus())
        .isEqualTo(VerificationStatus.PENDING);
    assertThat(h.events(EmployerVerified.class, other.employerId())).hasSize(1);
  }

  @Test
  @DisplayName(
      "T-BC05-A37 AC-BC05-38 Q-SAGA-05 a MANUAL_REVIEW case 30 days later, after worker and reconciler runs: still MANUAL_REVIEW, no decision, no event")
  void noAutomaticDecision() {
    Registered r = h.givenManualReview("C-3001");
    List<IntegrationEvent> before = h.events.events();

    h.clock.advance(Duration.ofDays(30));
    h.worker.runOnce();
    h.reconciler.run();

    assertThat(h.openCase(r.employerId()).state()).isEqualTo("MANUAL_REVIEW");
    assertThat(h.openCase(r.employerId()).decisions()).isEmpty();
    assertThat(h.events.events()).isEqualTo(before);
    assertThat(h.employer(r.employerId()).verificationStatus())
        .isEqualTo(VerificationStatus.PENDING);
  }

  @Test
  @DisplayName(
      "Q-BC05-P08 INV-03 an all-MATCH result for an employer banned in between: no #21a while BANNED (deferred, no WARN loop); after reinstatement the reconciler applies VERIFIED and one #21a")
  void bannedInBetweenIsDeferred() {
    Registered r = h.givenOpenRequest("C-4001");
    assertSuccess(h.adminCommands.ban(r.employerId(), EmployerHarness.ADMIN, "fraud"));
    h.registry.allMatch();

    h.worker.runOnce();
    h.reconciler.run();

    assertThat(h.latestRequest(r.employerId()).state()).isEqualTo(VerificationState.VERIFIED);
    assertThat(h.employer(r.employerId()).verificationStatus())
        .isNotEqualTo(VerificationStatus.VERIFIED);
    assertThat(h.events(EmployerVerified.class, r.employerId())).isEmpty();

    assertSuccess(h.adminCommands.reinstate(r.employerId(), EmployerHarness.ADMIN));
    h.reconciler.run();

    assertThat(h.employer(r.employerId()).verificationStatus())
        .isEqualTo(VerificationStatus.VERIFIED);
    assertThat(h.events(EmployerVerified.class, r.employerId())).hasSize(1);
  }
}
