package org.jobsite.employer.domain.model;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.employer.domain.event.EmployerEvent;
import org.junit.jupiter.api.Test;

/** The verification state machine (INV-08, package §8). */
class VerificationRequestTest {

  private static final Instant T0 = Employers.T0;
  private static final Instant T1 = T0.plus(Duration.ofMinutes(1));
  private final UserAccountId officer = Employers.user();

  private static VerificationRequest open() {
    return VerificationRequest.open(
        new VerificationRequestId(UUID.randomUUID()), new EmployerId(UUID.randomUUID()), T0);
  }

  private static RegistryCheckResult result(CheckOutcome reg, CheckOutcome vat, CheckOutcome mob) {
    return new RegistryCheckResult(reg, vat, mob, T1);
  }

  private static VerificationRequest manualReview() {
    VerificationRequest r = open();
    r.recordAutoCheckResult(
        result(CheckOutcome.UNAVAILABLE, CheckOutcome.MATCH, CheckOutcome.MATCH), T1);
    r.pullDomainEvents();
    return r;
  }

  @Test
  void opensInAutoCheckPending() {
    VerificationRequest r = open();

    assertThat(r.state()).isEqualTo(VerificationState.AUTO_CHECK_PENDING);
    assertThat(r.state().isOpen()).isTrue();
    assertThat(r.closedAt()).isNull();
    assertThat(r.autoCheckResult()).isNull();
  }

  @Test
  void allMatchVerifiesAndClosesWithoutEvent() {
    VerificationRequest r = open();

    Result<VerificationState> s =
        r.recordAutoCheckResult(
            result(CheckOutcome.MATCH, CheckOutcome.MATCH, CheckOutcome.MATCH), T1);

    assertThat(s.value()).isEqualTo(VerificationState.VERIFIED);
    assertThat(r.closedAt()).isEqualTo(T1);
    assertThat(r.method()).isEqualTo(VerificationMethod.AUTO);
    assertThat(r.state().isOpen()).isFalse();
    assertThat(r.domainEvents()).isEmpty();
  }

  @Test
  void anyNonMatchGoesToManualReviewWithAutoCheckFailed() {
    VerificationRequest r = open();

    Result<VerificationState> s =
        r.recordAutoCheckResult(
            result(CheckOutcome.MATCH, CheckOutcome.MISMATCH, CheckOutcome.UNAVAILABLE), T1);

    assertThat(s.value()).isEqualTo(VerificationState.MANUAL_REVIEW);
    assertThat(r.closedAt()).isNull();
    assertThat(r.domainEvents()).singleElement().isInstanceOf(EmployerEvent.AutoCheckFailed.class);
  }

  @Test
  void resultCanBeRecordedOnlyOnce() {
    VerificationRequest r = manualReview();

    Result<VerificationState> again =
        r.recordAutoCheckResult(
            result(CheckOutcome.MATCH, CheckOutcome.MATCH, CheckOutcome.MATCH), T1);

    assertThat(again.isFailure()).isTrue();
    assertThat(r.state()).isEqualTo(VerificationState.MANUAL_REVIEW);
  }

  @Test
  void officerCannotDecideWhileAutoCheckPending() {
    VerificationRequest r = open();

    assertThat(r.approve(officer, T1).error().code())
        .isEqualTo("EMPLOYER_VERIFICATION_INVALID_TRANSITION");
    assertThat(r.reject(officer, "x", T1).isFailure()).isTrue();
    assertThat(r.markContacted(officer, "n", T1).isFailure()).isTrue();
    assertThat(r.state()).isEqualTo(VerificationState.AUTO_CHECK_PENDING);
  }

  @Test
  void approveFromManualReviewIsManualVerification() {
    VerificationRequest r = manualReview();

    assertThat(r.approve(officer, T1).isSuccess()).isTrue();

    assertThat(r.state()).isEqualTo(VerificationState.VERIFIED);
    assertThat(r.method()).isEqualTo(VerificationMethod.MANUAL);
    assertThat(r.closedAt()).isEqualTo(T1);
    assertThat(r.decisions())
        .singleElement()
        .extracting(VerificationDecision::officerId)
        .isEqualTo(officer);
    assertThat(r.approve(officer, T1).isFailure()).as("closed").isTrue();
  }

  @Test
  void rejectNeedsReasonAndRaisesRejected() {
    VerificationRequest r = manualReview();

    assertThat(r.reject(officer, " ", T1).error().code())
        .isEqualTo("EMPLOYER_VERIFICATION_REASON_REQUIRED");
    assertThat(r.state()).isEqualTo(VerificationState.MANUAL_REVIEW);

    assertThat(r.reject(officer, "documents invalid", T1).isSuccess()).isTrue();
    assertThat(r.state()).isEqualTo(VerificationState.REJECTED);
    assertThat(r.domainEvents())
        .singleElement()
        .isInstanceOf(EmployerEvent.VerificationRejected.class);
  }

  @Test
  void contactedAndBackToManualReview() {
    VerificationRequest r = manualReview();

    assertThat(r.returnToManualReview(officer, T1).isFailure()).as("not contacted").isTrue();
    assertThat(r.markContacted(officer, "called", T1).isSuccess()).isTrue();
    assertThat(r.state()).isEqualTo(VerificationState.CONTACTED);
    assertThat(r.markContacted(officer, "again", T1).isFailure()).isTrue();
    assertThat(r.returnToManualReview(officer, T1).isSuccess()).isTrue();
    assertThat(r.state()).isEqualTo(VerificationState.MANUAL_REVIEW);
    assertThat(r.decisions()).hasSize(2);
  }

  @Test
  void approveFromContacted() {
    VerificationRequest r = manualReview();
    r.markContacted(officer, "called", T1);

    assertThat(r.approve(officer, T1).isSuccess()).isTrue();
    assertThat(r.state()).isEqualTo(VerificationState.VERIFIED);
  }

  @Test
  void failureReasonOfRegistryResult() {
    assertThat(
            result(CheckOutcome.UNAVAILABLE, CheckOutcome.MATCH, CheckOutcome.MATCH)
                .failureReason())
        .isEqualTo("REGISTRY_UNAVAILABLE");
    assertThat(result(CheckOutcome.MATCH, CheckOutcome.MISMATCH, CheckOutcome.MATCH).allMatch())
        .isFalse();
    assertThat(result(CheckOutcome.MATCH, CheckOutcome.MATCH, CheckOutcome.MATCH).allMatch())
        .isTrue();
  }
}
