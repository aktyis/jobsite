package org.jobsite.employer.domain.policy;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.employer.domain.event.EmployerEvent;
import org.jobsite.employer.domain.model.CheckOutcome;
import org.jobsite.employer.domain.model.Employer;
import org.jobsite.employer.domain.model.Employers;
import org.jobsite.employer.domain.model.RegistryCheckResult;
import org.jobsite.employer.domain.model.VerificationMethod;
import org.jobsite.employer.domain.model.VerificationRequest;
import org.jobsite.employer.domain.model.VerificationRequestId;
import org.jobsite.employer.domain.model.VerificationStatus;
import org.junit.jupiter.api.Test;

/** SAGA-EV-3: the employer follows its latest request; verifiedAt is the sync time. */
class EmployerVerificationAlignmentTest {

  private static final Instant SYNC = Employers.T0.plus(Duration.ofMinutes(7));
  private final UserAccountId owner = Employers.user();

  private static VerificationRequest verified(Employer e) {
    VerificationRequest r =
        VerificationRequest.open(
            new VerificationRequestId(UUID.randomUUID()), e.id(), Employers.T0);
    r.recordAutoCheckResult(
        new RegistryCheckResult(
            CheckOutcome.MATCH, CheckOutcome.MATCH, CheckOutcome.MATCH, Employers.T0),
        Employers.T0);
    return r;
  }

  @Test
  void verifiedRequestVerifiesActiveEmployerAtTheGivenTimeOnce() {
    Employer e = Employers.active(owner);
    VerificationRequest r = verified(e);

    assertThat(EmployerVerificationAlignment.align(e, r, SYNC)).isTrue();

    assertThat(e.verificationStatus()).isEqualTo(VerificationStatus.VERIFIED);
    assertThat(e.verificationMethod()).isEqualTo(VerificationMethod.AUTO);
    assertThat(e.verifiedAt()).isEqualTo(SYNC);
    assertThat(e.lastAppliedVerificationRequestId()).isEqualTo(r.id());
    assertThat(e.hasVerifiedBadge()).isTrue();
    assertThat(e.pullDomainEvents()).singleElement().isInstanceOf(EmployerEvent.Verified.class);

    assertThat(EmployerVerificationAlignment.align(e, r, SYNC.plusSeconds(60))).isFalse();
    assertThat(e.verifiedAt()).isEqualTo(SYNC);
    assertThat(e.domainEvents()).isEmpty();
  }

  @Test
  void verifiedRequestIsDeferredWhileEmployerIsBanned() {
    Employer e = Employers.active(owner);
    e.ban("fraud", Employers.T0);
    VerificationRequest r = verified(e);

    assertThat(EmployerVerificationAlignment.align(e, r, SYNC)).isFalse();
    assertThat(e.verificationStatus()).isNotEqualTo(VerificationStatus.VERIFIED);

    e.reinstate(SYNC);
    assertThat(EmployerVerificationAlignment.align(e, r, SYNC)).isTrue();
    assertThat(e.verificationStatus()).isEqualTo(VerificationStatus.VERIFIED);
  }

  @Test
  void openRequestMakesEmployerPendingAndRejectedMakesItUnverified() {
    Employer e = Employers.active(owner);
    VerificationRequest r =
        VerificationRequest.open(
            new VerificationRequestId(UUID.randomUUID()), e.id(), Employers.T0);
    r.recordAutoCheckResult(
        new RegistryCheckResult(
            CheckOutcome.UNAVAILABLE, CheckOutcome.MATCH, CheckOutcome.MATCH, Employers.T0),
        Employers.T0);

    assertThat(EmployerVerificationAlignment.align(e, r, SYNC)).as("already PENDING").isFalse();

    r.reject(Employers.user(), "invalid", SYNC);
    assertThat(EmployerVerificationAlignment.align(e, r, SYNC)).isTrue();
    assertThat(e.verificationStatus()).isEqualTo(VerificationStatus.UNVERIFIED);
    assertThat(EmployerVerificationAlignment.align(e, r, SYNC)).isFalse();
  }

  /** REVOKED employer with an open second request in MANUAL_REVIEW, already synced to PENDING. */
  private VerificationRequest reverifiedInManualReview(Employer e) {
    VerificationRequest r1 = verified(e);
    EmployerVerificationAlignment.align(e, r1, SYNC);
    e.revokeVerification("fraud", SYNC);
    e.pullDomainEvents();
    VerificationRequest r2 =
        VerificationRequest.open(new VerificationRequestId(UUID.randomUUID()), e.id(), SYNC);
    assertThat(EmployerVerificationAlignment.align(e, r2, SYNC)).isTrue();
    assertThat(e.verificationStatus()).isEqualTo(VerificationStatus.PENDING);
    assertThat(e.lastAppliedVerificationRequestId())
        .as("pending is not an applied outcome")
        .isEqualTo(r1.id());
    r2.recordAutoCheckResult(
        new RegistryCheckResult(
            CheckOutcome.UNAVAILABLE, CheckOutcome.MATCH, CheckOutcome.MATCH, SYNC),
        SYNC);
    return r2;
  }

  @Test
  void reverificationThenApprovalVerifiesTheEmployerOnce() {
    Employer e = Employers.active(owner);
    VerificationRequest r2 = reverifiedInManualReview(e);
    Instant later = SYNC.plus(Duration.ofHours(1));

    r2.approve(Employers.user(), later);

    assertThat(EmployerVerificationAlignment.align(e, r2, later)).isTrue();
    assertThat(e.verificationStatus()).isEqualTo(VerificationStatus.VERIFIED);
    assertThat(e.verificationMethod()).isEqualTo(VerificationMethod.MANUAL);
    assertThat(e.verifiedAt()).isEqualTo(later);
    assertThat(e.lastAppliedVerificationRequestId()).isEqualTo(r2.id());
    assertThat(e.pullDomainEvents()).singleElement().isInstanceOf(EmployerEvent.Verified.class);
    assertThat(EmployerVerificationAlignment.align(e, r2, later)).isFalse();
  }

  @Test
  void reverificationThenRejectionMakesTheEmployerUnverified() {
    Employer e = Employers.active(owner);
    VerificationRequest r2 = reverifiedInManualReview(e);

    r2.reject(Employers.user(), "documents invalid", SYNC);

    assertThat(EmployerVerificationAlignment.align(e, r2, SYNC)).isTrue();
    assertThat(e.verificationStatus()).isEqualTo(VerificationStatus.UNVERIFIED);
    assertThat(e.lastAppliedVerificationRequestId()).isEqualTo(r2.id());
    assertThat(EmployerVerificationAlignment.align(e, r2, SYNC)).isFalse();
  }

  @Test
  void aPendingEmployerWhoseAppliedRequestIsTerminalIsRealigned() {
    Employer e = Employers.active(owner);
    VerificationRequest r = verified(e);
    EmployerVerificationAlignment.align(e, r, SYNC);
    Employer stale =
        Employer.rehydrate(e.id(), e.version(), withStatus(e.state(), VerificationStatus.PENDING));

    assertThat(EmployerVerificationAlignment.align(stale, r, SYNC)).isTrue();
    assertThat(stale.verificationStatus()).isEqualTo(VerificationStatus.VERIFIED);
  }

  @Test
  void anOpenRequestNeverDowngradesAVerifiedEmployer() {
    Employer e = Employers.active(owner);
    EmployerVerificationAlignment.align(e, verified(e), SYNC);
    VerificationRequest stray =
        VerificationRequest.open(new VerificationRequestId(UUID.randomUUID()), e.id(), SYNC);

    assertThat(EmployerVerificationAlignment.align(e, stray, SYNC)).isFalse();
    assertThat(e.verificationStatus()).isEqualTo(VerificationStatus.VERIFIED);
  }

  private static Employer.State withStatus(Employer.State s, VerificationStatus status) {
    return new Employer.State(
        s.companyIdentity(),
        s.contact(),
        s.preferredLanguage(),
        s.registrationStep(),
        s.status(),
        s.statusReason(),
        status,
        s.verificationMethod(),
        s.verifiedAt(),
        s.lastAppliedVerificationRequestId(),
        s.profile(),
        s.logo(),
        s.images(),
        s.documents(),
        s.members(),
        s.registeredAt());
  }
}
