package org.jobsite.employer.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.jobsite.employer.acceptance.support.ResultAssertions.assertFailure;
import static org.jobsite.employer.acceptance.support.ResultAssertions.assertSuccess;

import java.time.Duration;
import java.time.Instant;
import org.jobsite.buildingblocks.domain.ErrorKind;
import org.jobsite.buildingblocks.testing.TestActors;
import org.jobsite.employer.acceptance.support.Codes;
import org.jobsite.employer.acceptance.support.EmployerHarness;
import org.jobsite.employer.acceptance.support.EmployerHarness.Registered;
import org.jobsite.employer.application.EmployerSettings;
import org.jobsite.employer.application.command.RegisterEmployerCommand;
import org.jobsite.employer.application.query.GetVerificationStatusQuery;
import org.jobsite.employer.application.query.VerificationStatusDto;
import org.jobsite.employer.contracts.api.VerificationCaseView;
import org.jobsite.employer.contracts.events.EmployerVerificationFailed;
import org.jobsite.employer.contracts.events.EmployerVerified;
import org.jobsite.employer.domain.model.CheckOutcome;
import org.jobsite.employer.domain.model.MembershipRole;
import org.jobsite.employer.domain.model.VerificationMethod;
import org.jobsite.employer.domain.model.VerificationRequestId;
import org.jobsite.employer.domain.model.VerificationState;
import org.jobsite.employer.domain.model.VerificationStatus;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Slice S7 (SAGA) — open on own #20, worker outside any unit of work, two top-level sends, status
 * query, reverification (package §14.1 steps 3–6; Saga §3 SAGA-EV-1, SAGA-EV-2, SAGA-EV-3 part 1).
 */
@Tag("BC-05")
class AutomaticVerificationAcceptanceTest {

  private static final EmployerSettings SHORT_TIMEOUT =
      new EmployerSettings(
          Duration.ofMillis(300), 20, Duration.ofSeconds(60), Duration.ofMinutes(5));

  private final EmployerHarness h = new EmployerHarness();

  /** T-SAGA-EmployerVerification-02 for every case of this class (test audit S-5). */
  @AfterEach
  void registryNeverReachedInsideAUnit() {
    assertThat(h.unitWatch.violations()).isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC05-A08 T-SAGA-EmployerVerification-01 AC-BC05-07 AC-BC05-34 own #20 opens exactly one request AUTO_CHECK_PENDING without calling the registry; a second #20 (new eventId) is Success and opens no second request")
  void openOnActivated() {
    Registered r = h.givenActive("C-1001");

    assertSuccess(h.deliverOwnActivated(r.employerId()));

    assertThat(h.openCase(r.employerId()).state()).isEqualTo("AUTO_CHECK_PENDING");
    assertThat(h.registry.calls()).isEmpty();

    assertSuccess(h.deliverOwnActivated(r.employerId()));

    assertThat(h.requests(r.employerId())).hasSize(1);
    assertThat(h.requests(r.employerId()).get(0).state())
        .isEqualTo(VerificationState.AUTO_CHECK_PENDING);
    assertThat(h.registry.calls()).isEmpty();
    assertThat(h.employer(r.employerId()).verificationStatus())
        .isEqualTo(VerificationStatus.PENDING);
  }

  @Test
  @DisplayName(
      "T-BC05-A06 T-SAGA-EmployerVerification-02 AC-BC05-08 AC-BC05-10 AC-BC05-11 AC-BC05-34 worker with the stub registry: three checks outside any unit of work, MANUAL_REVIEW, results stored per check, one #21b REGISTRY_UNAVAILABLE, employer PENDING after the sync")
  void stubRegistryGoesToManualReview() {
    Registered r = h.givenOpenRequest("C-2001");

    h.worker.runOnce();

    assertThat(h.unitWatch.violations()).isEmpty();
    assertThat(h.registry.calls("reg")).containsExactly("reg:REG-C-2001");
    assertThat(h.registry.calls("vat")).containsExactly("vat:VAT-C-2001");
    assertThat(h.registry.calls("mobile")).hasSize(1);
    VerificationCaseView c = h.openCase(r.employerId());
    assertThat(c.state()).isEqualTo("MANUAL_REVIEW");
    assertThat(c.autoCheckResult())
        .containsEntry("registrationNumber", "UNAVAILABLE")
        .containsEntry("vatNumber", "UNAVAILABLE")
        .containsEntry("mobile", "UNAVAILABLE")
        .containsKey("checkedAt");
    assertThat(h.events(EmployerVerificationFailed.class, r.employerId()))
        .containsExactly(new EmployerVerificationFailed(r.employerId(), "REGISTRY_UNAVAILABLE"));
    assertThat(h.events(EmployerVerified.class, r.employerId())).isEmpty();
    assertThat(h.employer(r.employerId()).verificationStatus())
        .isEqualTo(VerificationStatus.PENDING);
  }

  @Test
  @DisplayName(
      "AC-BC05-10 Q-BC05-P16 GET verification for members after the stub check: (PENDING, MANUAL_REVIEW, verification.manual-review); a non-member -> EMPLOYER_NOT_MEMBER (FORBIDDEN)")
  void verificationStatusQuery() {
    Registered r = h.givenManualReview("C-2002");
    var recruiter = TestActors.employerRecruiter(h.givenMember(r, MembershipRole.RECRUITER));
    VerificationStatusDto expected =
        new VerificationStatusDto("PENDING", "MANUAL_REVIEW", "verification.manual-review");

    assertThat(
            assertSuccess(
                h.bus.ask(new GetVerificationStatusQuery(r.employerId(), r.ownerActor()))))
        .isEqualTo(expected);
    assertThat(assertSuccess(h.bus.ask(new GetVerificationStatusQuery(r.employerId(), recruiter))))
        .isEqualTo(expected);
    assertFailure(
        h.bus.ask(
            new GetVerificationStatusQuery(r.employerId(), TestActors.employerOwner(h.newUser()))),
        Codes.NOT_MEMBER,
        ErrorKind.FORBIDDEN);
  }

  @Test
  @DisplayName(
      "T-BC05-A07 T-SAGA-EmployerVerification-03 AC-BC05-09 registry MATCH x3: request VERIFIED (closed), employer VERIFIED method AUTO, exactly one #21a; a second worker run changes nothing")
  void allMatchVerifies() {
    Registered r = h.givenOpenRequest("C-3001");
    h.registry.allMatch();
    h.clock.advance(Duration.ofSeconds(5));
    Instant at = h.clock.instant();

    h.worker.runOnce();
    h.worker.runOnce();

    assertThat(h.unitWatch.violations()).isEmpty();
    assertThat(h.latestRequest(r.employerId()).state()).isEqualTo(VerificationState.VERIFIED);
    assertThat(h.verificationReader.findOpenCase(r.employerId())).isEmpty();
    assertThat(h.employer(r.employerId()).verificationStatus())
        .isEqualTo(VerificationStatus.VERIFIED);
    assertThat(h.employer(r.employerId()).verificationMethod()).isEqualTo(VerificationMethod.AUTO);
    assertThat(h.events(EmployerVerified.class, r.employerId()))
        .containsExactly(new EmployerVerified(r.employerId(), "AUTO", at));
    assertThat(h.events(EmployerVerificationFailed.class, r.employerId())).isEmpty();
    assertThat(h.registry.calls("reg")).hasSize(1);
  }

  @Test
  @DisplayName(
      "AC-BC05-10 one MISMATCH (VAT) -> MANUAL_REVIEW and #21b reason CHECK_MISMATCH:vatNumber")
  void mismatchReason() {
    Registered r = h.givenOpenRequest("C-3002");
    h.registry.answer(CheckOutcome.MATCH, CheckOutcome.MISMATCH, CheckOutcome.MATCH);

    h.worker.runOnce();

    assertThat(h.openCase(r.employerId()).state()).isEqualTo("MANUAL_REVIEW");
    assertThat(h.events(EmployerVerificationFailed.class, r.employerId()))
        .containsExactly(
            new EmployerVerificationFailed(r.employerId(), "CHECK_MISMATCH:vatNumber"));
  }

  @Test
  @DisplayName(
      "AC-BC05-08 BC05-Q01 no VAT number: the VAT check is UNAVAILABLE without a registry call; the other two are called")
  void missingVatNotCalled() {
    RegisterEmployerCommand c = h.registration("C-3003");
    Registered r =
        h.givenActivated(
            h.givenRegistered(
                new RegisterEmployerCommand(
                    c.companyName(),
                    c.email(),
                    c.mobile(),
                    c.companyId(),
                    c.registrationNumber(),
                    null,
                    c.password(),
                    c.preferredLanguage())));
    assertSuccess(h.deliverOwnActivated(r.employerId()));
    h.registry.allMatch();

    h.worker.runOnce();

    assertThat(h.registry.calls("vat")).isEmpty();
    assertThat(h.registry.calls("reg")).hasSize(1);
    assertThat(h.registry.calls("mobile")).hasSize(1);
    VerificationCaseView v = h.openCase(r.employerId());
    assertThat(v.state()).isEqualTo("MANUAL_REVIEW");
    assertThat(v.autoCheckResult()).containsEntry("vatNumber", "UNAVAILABLE");
  }

  @Test
  @DisplayName(
      "AC-BC05-08 package §7 a registry that throws gives UNAVAILABLE for every check -> MANUAL_REVIEW, #21b REGISTRY_UNAVAILABLE")
  void registryExceptionIsUnavailable() {
    Registered r = h.givenOpenRequest("C-3004");
    h.registry.failWith(new IllegalStateException("registry down"));

    h.worker.runOnce();

    assertThat(h.openCase(r.employerId()).autoCheckResult())
        .containsEntry("registrationNumber", "UNAVAILABLE")
        .containsEntry("vatNumber", "UNAVAILABLE")
        .containsEntry("mobile", "UNAVAILABLE");
    assertThat(h.events(EmployerVerificationFailed.class, r.employerId()))
        .containsExactly(new EmployerVerificationFailed(r.employerId(), "REGISTRY_UNAVAILABLE"));
  }

  @Test
  @DisplayName(
      "T-BC05-A29 package §9.2 the registry timeout defaults to 3 s (EmployerSettings.defaults(); the IT context pins registry-timeout=PT3S)")
  void registryTimeoutDefault() {
    assertThat(EmployerSettings.defaults().registryTimeout()).isEqualTo(Duration.ofSeconds(3));
  }

  @Test
  @DisplayName(
      "T-BC05-A29 T-SAGA-EmployerVerification-04 Q-BC05-P10b registry MATCH but the VAT check outlasts the timeout (scaled: timeout 300 ms, VAT 1 s): VAT UNAVAILABLE once the timeout passed, MANUAL_REVIEW, #21b; the run waits for the timeout but not for the slow check")
  void vatTimeout() {
    EmployerHarness fast = new EmployerHarness(SHORT_TIMEOUT);
    Registered r = fast.givenOpenRequest("C-4001");
    fast.registry.allMatch().delayVat(Duration.ofSeconds(1));

    long start = System.nanoTime();
    fast.worker.runOnce();
    Duration elapsed = Duration.ofNanos(System.nanoTime() - start);

    assertThat(elapsed)
        .isGreaterThanOrEqualTo(SHORT_TIMEOUT.registryTimeout())
        .isLessThan(Duration.ofMillis(900));
    VerificationCaseView v = fast.openCase(r.employerId());
    assertThat(v.state()).isEqualTo("MANUAL_REVIEW");
    assertThat(v.autoCheckResult())
        .containsEntry("vatNumber", "UNAVAILABLE")
        .containsEntry("registrationNumber", "MATCH")
        .containsEntry("mobile", "MATCH");
    assertThat(fast.events(EmployerVerificationFailed.class, r.employerId()))
        .containsExactly(new EmployerVerificationFailed(r.employerId(), "REGISTRY_UNAVAILABLE"));
    assertThat(fast.unitWatch.violations()).isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC05-A29 a VAT check that answers within the timeout (100 ms of 300 ms) counts: all MATCH -> VERIFIED (AUTO)")
  void vatWithinTimeout() {
    EmployerHarness fast = new EmployerHarness(SHORT_TIMEOUT);
    Registered r = fast.givenOpenRequest("C-4002");
    fast.registry.allMatch().delayVat(Duration.ofMillis(100));

    fast.worker.runOnce();

    assertThat(fast.latestRequest(r.employerId()).state()).isEqualTo(VerificationState.VERIFIED);
    assertThat(fast.events(EmployerVerified.class, r.employerId())).hasSize(1);
    assertThat(fast.unitWatch.violations()).isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC05-A32 AC-BC05-34 Q-BC05-P03 the worker claimed a request and crashed before RecordAutoCheckResult: still AUTO_CHECK_PENDING; not re-checked while the 60 s lease holds; after the lease it is checked again and moves on with exactly one #21b")
  void crashBeforeRecordIsRetriedAfterLease() {
    Registered r = h.givenOpenRequest("C-5001");
    h.verificationRequests.unreachable(r.employerId());

    // The worker may propagate or log the crash; either is fine (A32 asserts the state after it).
    Throwable unused = catchThrowable(h.worker::runOnce);

    h.verificationRequests.reachable(r.employerId());
    assertThat(h.registry.calls("reg")).hasSize(1);
    assertThat(h.openCase(r.employerId()).state()).isEqualTo("AUTO_CHECK_PENDING");
    assertThat(h.events(EmployerVerificationFailed.class, r.employerId())).isEmpty();

    h.worker.runOnce();
    assertThat(h.registry.calls("reg")).as("lease still held").hasSize(1);
    assertThat(h.openCase(r.employerId()).state()).isEqualTo("AUTO_CHECK_PENDING");

    h.clock.advance(Duration.ofSeconds(61));
    h.worker.runOnce();

    assertThat(h.registry.calls("reg")).hasSize(2);
    assertThat(h.openCase(r.employerId()).state()).isEqualTo("MANUAL_REVIEW");
    assertThat(h.events(EmployerVerificationFailed.class, r.employerId())).hasSize(1);
  }

  @Test
  @DisplayName(
      "T-BC05-A33 Q-BC05-P02 REVOKED employer, OWNER RequestReverification: new request AUTO_CHECK_PENDING and employer PENDING; then the worker (stub) -> MANUAL_REVIEW + #21b")
  void reverificationAfterRevocation() {
    Registered r = h.givenVerified("C-6001");
    assertSuccess(
        h.adminCommands.revokeVerification(r.employerId(), EmployerHarness.OFFICER, "fraud"));
    int failedBefore = h.events(EmployerVerificationFailed.class, r.employerId()).size();

    VerificationRequestId id =
        assertSuccess(h.verificationProcess.requestReverification(r.employerId(), r.ownerActor()));

    VerificationCaseView c = h.openCase(r.employerId());
    assertThat(c.verificationRequestId()).isEqualTo(id.value());
    assertThat(c.state()).isEqualTo("AUTO_CHECK_PENDING");
    assertThat(h.employer(r.employerId()).verificationStatus())
        .isEqualTo(VerificationStatus.PENDING);
    assertThat(h.requests(r.employerId())).hasSize(2);

    h.worker.runOnce();

    assertThat(h.openCase(r.employerId()).state()).isEqualTo("MANUAL_REVIEW");
    assertThat(h.events(EmployerVerificationFailed.class, r.employerId()))
        .hasSize(failedBefore + 1);
  }

  @Test
  @DisplayName(
      "package §10 RequestReverification refusals: open request -> _VERIFICATION_OPEN_EXISTS, VERIFIED -> _ALREADY_VERIFIED, RECRUITER -> _NOT_OWNER, BANNED -> _NOT_ACTIVE")
  void reverificationRefusals() {
    Registered open = h.givenOpenRequest("C-7001");
    assertFailure(
        h.verificationProcess.requestReverification(open.employerId(), open.ownerActor()),
        Codes.VERIFICATION_OPEN_EXISTS,
        ErrorKind.CONFLICT);

    Registered verified = h.givenVerified("C-7002");
    assertFailure(
        h.verificationProcess.requestReverification(verified.employerId(), verified.ownerActor()),
        Codes.ALREADY_VERIFIED);
    assertFailure(
        h.verificationProcess.requestReverification(
            verified.employerId(),
            TestActors.employerRecruiter(h.givenMember(verified, MembershipRole.RECRUITER))),
        Codes.NOT_OWNER,
        ErrorKind.FORBIDDEN);

    Registered banned = h.givenManualReview("C-7003");
    assertSuccess(h.officer.reject(banned.employerId(), EmployerHarness.OFFICER, "docs invalid"));
    assertSuccess(h.adminCommands.ban(banned.employerId(), EmployerHarness.ADMIN, "fraud"));
    assertFailure(
        h.verificationProcess.requestReverification(banned.employerId(), banned.ownerActor()),
        Codes.NOT_ACTIVE,
        ErrorKind.INVALID_STATE);
    assertThat(h.requests(banned.employerId())).hasSize(1);
  }

  @Test
  @DisplayName(
      "Q-BC05-P16 nextStepMessageKey per state: AUTO_CHECK_PENDING -> verification.auto-check; VERIFIED -> verification.verified; REJECTED -> verification.rejected")
  void nextStepKeys() {
    Registered r = h.givenOpenRequest("C-8001");
    assertThat(status(r).nextStepMessageKey()).isEqualTo("verification.auto-check");
    assertThat(status(r).requestState()).isEqualTo("AUTO_CHECK_PENDING");

    Registered v = h.givenVerified("C-8002");
    assertThat(status(v))
        .isEqualTo(new VerificationStatusDto("VERIFIED", "VERIFIED", "verification.verified"));

    Registered x = h.givenManualReview("C-8003");
    assertSuccess(h.officer.reject(x.employerId(), EmployerHarness.OFFICER, "docs invalid"));
    assertThat(status(x))
        .isEqualTo(new VerificationStatusDto("UNVERIFIED", "REJECTED", "verification.rejected"));
  }

  private VerificationStatusDto status(Registered r) {
    return assertSuccess(h.bus.ask(new GetVerificationStatusQuery(r.employerId(), r.ownerActor())));
  }
}
