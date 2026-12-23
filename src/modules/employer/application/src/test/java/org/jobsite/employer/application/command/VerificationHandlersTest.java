package org.jobsite.employer.application.command;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.buildingblocks.testing.MutableClock;
import org.jobsite.buildingblocks.testing.RecordingEventPublisher;
import org.jobsite.buildingblocks.testing.SequentialIdGenerator;
import org.jobsite.employer.contracts.events.EmployerVerified;
import org.jobsite.employer.domain.model.CheckOutcome;
import org.jobsite.employer.domain.model.Employer;
import org.jobsite.employer.domain.model.RegistryCheckResult;
import org.jobsite.employer.domain.model.VerificationRequest;
import org.jobsite.employer.domain.model.VerificationRequestId;
import org.jobsite.employer.domain.model.VerificationState;
import org.jobsite.employer.domain.model.VerificationStatus;
import org.junit.jupiter.api.Test;

/** Claim, record and sync (SAGA-EV-2/3): lease from the settings, verifiedAt from the Clock. */
class VerificationHandlersTest {

  private final Fixtures.Employers employers = new Fixtures.Employers();
  private final Fixtures.Requests requests = new Fixtures.Requests();
  private final MutableClock clock = new MutableClock(Fixtures.T0);
  private final RecordingEventPublisher events = new RecordingEventPublisher();
  private final UserAccountId owner = new UserAccountId(UUID.randomUUID());
  private final Employer employer = employers.put(Fixtures.activeEmployer(owner, "C-V1"));
  private final VerificationRequest request =
      VerificationRequest.open(
          VerificationRequestId.newId(new SequentialIdGenerator()), employer.id(), Fixtures.T0);

  {
    requests.add(request);
  }

  private RegistryCheckResult allMatch() {
    return new RegistryCheckResult(
        CheckOutcome.MATCH, CheckOutcome.MATCH, CheckOutcome.MATCH, clock.instant());
  }

  @Test
  void claimReturnsIdentityAndMobileWithTheConfiguredLease() {
    List<ClaimedAutoCheck> claimed =
        new ClaimAutoCheckBatchHandler(requests, employers, 20, Duration.ofSeconds(60), clock)
            .handle(new ClaimAutoCheckBatchCommand())
            .value();

    assertThat(claimed)
        .singleElement()
        .satisfies(c -> {
          assertThat(c.requestId()).isEqualTo(request.id());
          assertThat(c.employerId()).isEqualTo(employer.id());
          assertThat(c.companyIdentity()).isEqualTo(employer.companyIdentity());
          assertThat(c.mobile()).isEqualTo(employer.contact().mobile());
          assertThat(c.leaseUntil()).isEqualTo(clock.instant().plusSeconds(60));
        });
    assertThat(requests.leases).containsExactly(Duration.ofSeconds(60));
  }

  @Test
  void claimSkipsARequestWhoseEmployerIsMissing() {
    requests.add(
        VerificationRequest.open(
            new VerificationRequestId(UUID.randomUUID()),
            new org.jobsite.buildingblocks.sharedkernel.EmployerId(UUID.randomUUID()),
            Fixtures.T0));

    assertThat(
            new ClaimAutoCheckBatchHandler(requests, employers, 20, Duration.ofSeconds(60), clock)
                .handle(new ClaimAutoCheckBatchCommand())
                .value())
        .extracting(ClaimedAutoCheck::requestId)
        .containsExactly(request.id());
  }

  @Test
  void aLateRecordOnARequestThatLeftAutoCheckIsRefused() {
    RecordAutoCheckResultHandler handler =
        new RecordAutoCheckResultHandler(requests, events, clock);
    RegistryCheckResult unavailable =
        new RegistryCheckResult(
            CheckOutcome.UNAVAILABLE,
            CheckOutcome.UNAVAILABLE,
            CheckOutcome.UNAVAILABLE,
            clock.instant());
    assertThat(handler.handle(new RecordAutoCheckResultCommand(request.id(), unavailable)).value())
        .isEqualTo(VerificationState.MANUAL_REVIEW);
    int saves = requests.saves;
    events.clear();

    var late = handler.handle(new RecordAutoCheckResultCommand(request.id(), allMatch()));

    assertThat(late).isNotNull();
    assertThat(late.isFailure()).isTrue();
    assertThat(late.error().code()).isEqualTo("EMPLOYER_VERIFICATION_INVALID_TRANSITION");
    assertThat(request.state()).isEqualTo(VerificationState.MANUAL_REVIEW);
    assertThat(requests.saves).isEqualTo(saves);
    assertThat(events.events()).isEmpty();
  }

  @Test
  void recordUnknownRequestIsNotFound() {
    assertThat(
            new RecordAutoCheckResultHandler(requests, events, clock)
                .handle(
                    new RecordAutoCheckResultCommand(
                        new VerificationRequestId(UUID.randomUUID()), allMatch()))
                .error()
                .code())
        .isEqualTo("EMPLOYER_VERIFICATION_NOT_FOUND");
  }

  @Test
  void recordThenSyncVerifiesWithVerifiedAtFromTheInjectedClock() {
    assertThat(
            new RecordAutoCheckResultHandler(requests, events, clock)
                .handle(new RecordAutoCheckResultCommand(request.id(), allMatch()))
                .value())
        .isEqualTo(VerificationState.VERIFIED);
    assertThat(employer.verificationStatus()).isEqualTo(VerificationStatus.PENDING);

    clock.advance(Duration.ofMinutes(3));
    SyncEmployerVerificationStatusHandler sync =
        new SyncEmployerVerificationStatusHandler(employers, requests, events, clock);
    assertThat(sync.handle(new SyncEmployerVerificationStatusCommand(employer.id())).isSuccess())
        .isTrue();

    assertThat(employer.verificationStatus()).isEqualTo(VerificationStatus.VERIFIED);
    assertThat(employer.verifiedAt()).isEqualTo(clock.instant());
    assertThat(events.eventsOfType(EmployerVerified.class))
        .containsExactly(new EmployerVerified(employer.id(), "AUTO", clock.instant()));

    clock.advance(Duration.ofMinutes(3));
    sync.handle(new SyncEmployerVerificationStatusCommand(employer.id()));
    assertThat(events.eventsOfType(EmployerVerified.class)).hasSize(1);
    assertThat(employers.saves).isOne();
  }

  @Test
  void manualReviewRecordPublishesVerificationFailed() {
    RegistryCheckResult unavailable =
        new RegistryCheckResult(
            CheckOutcome.UNAVAILABLE,
            CheckOutcome.UNAVAILABLE,
            CheckOutcome.UNAVAILABLE,
            clock.instant());

    assertThat(
            new RecordAutoCheckResultHandler(requests, events, clock)
                .handle(new RecordAutoCheckResultCommand(request.id(), unavailable))
                .value())
        .isEqualTo(VerificationState.MANUAL_REVIEW);
    assertThat(events.events()).hasSize(1);
  }
}
