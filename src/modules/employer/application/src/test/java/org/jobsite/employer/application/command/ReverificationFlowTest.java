package org.jobsite.employer.application.command;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.buildingblocks.testing.MutableClock;
import org.jobsite.buildingblocks.testing.RecordingEventPublisher;
import org.jobsite.buildingblocks.testing.SequentialIdGenerator;
import org.jobsite.buildingblocks.testing.TestActors;
import org.jobsite.employer.contracts.events.EmployerVerified;
import org.jobsite.employer.domain.model.CheckOutcome;
import org.jobsite.employer.domain.model.Employer;
import org.jobsite.employer.domain.model.RegistryCheckResult;
import org.jobsite.employer.domain.model.VerificationRequest;
import org.jobsite.employer.domain.model.VerificationRequestId;
import org.jobsite.employer.domain.model.VerificationStatus;
import org.junit.jupiter.api.Test;

/**
 * Review B1: REVOKED → re-verification → officer decision → the sync (the reconciler's command)
 * moves the employer to VERIFIED or UNVERIFIED; it never stays PENDING.
 */
class ReverificationFlowTest {

  private final Fixtures.Employers employers = new Fixtures.Employers();
  private final Fixtures.Requests requests = new Fixtures.Requests();
  private final MutableClock clock = new MutableClock(Fixtures.T0);
  private final RecordingEventPublisher events = new RecordingEventPublisher();
  private final SequentialIdGenerator ids = new SequentialIdGenerator();
  private final UserAccountId owner = new UserAccountId(UUID.randomUUID());
  private final UserAccountId officer = new UserAccountId(UUID.randomUUID());
  private final Employer employer = employers.put(Fixtures.activeEmployer(owner, "C-R1"));
  private final SyncEmployerVerificationStatusHandler sync =
      new SyncEmployerVerificationStatusHandler(employers, requests, events, clock);

  private RegistryCheckResult result(CheckOutcome reg) {
    return new RegistryCheckResult(reg, CheckOutcome.MATCH, CheckOutcome.MATCH, clock.instant());
  }

  private void sync() {
    assertThat(sync.handle(new SyncEmployerVerificationStatusCommand(employer.id())).isSuccess())
        .isTrue();
  }

  /** Verified by R1, revoked, R2 requested by the OWNER and in MANUAL_REVIEW. */
  private VerificationRequest revokedThenReverifiedInManualReview() {
    VerificationRequest r1 =
        VerificationRequest.open(VerificationRequestId.newId(ids), employer.id(), clock.instant());
    requests.add(r1);
    r1.recordAutoCheckResult(result(CheckOutcome.MATCH), clock.instant());
    sync();
    assertThat(employer.revokeVerification("fraud", clock.instant()).isSuccess()).isTrue();
    employer.pullDomainEvents();
    clock.advance(Duration.ofMinutes(1));

    VerificationRequestId r2id =
        new RequestReverificationHandler(employers, requests, clock, ids)
            .handle(
                new RequestReverificationCommand(employer.id(), TestActors.employerOwner(owner)))
            .value();
    sync();
    assertThat(employer.verificationStatus()).isEqualTo(VerificationStatus.PENDING);
    VerificationRequest r2 = requests.findById(r2id).orElseThrow();
    new RecordAutoCheckResultHandler(requests, events, clock)
        .handle(new RecordAutoCheckResultCommand(r2id, result(CheckOutcome.UNAVAILABLE)));
    sync();
    assertThat(employer.verificationStatus()).isEqualTo(VerificationStatus.PENDING);
    events.clear();
    return r2;
  }

  @Test
  void approvalAfterReverificationVerifiesTheEmployer() {
    revokedThenReverifiedInManualReview();
    clock.advance(Duration.ofMinutes(5));

    assertThat(
            new OfficerDecisionHandler<>(
                    ApproveVerificationCommand.class,
                    ApproveVerificationCommand::employerId,
                    true,
                    (r, c, now) -> r.approve(c.officerId(), now),
                    employers,
                    requests,
                    events,
                    clock)
                .handle(new ApproveVerificationCommand(employer.id(), officer))
                .isSuccess())
        .isTrue();
    sync();

    assertThat(employer.verificationStatus()).isEqualTo(VerificationStatus.VERIFIED);
    assertThat(employer.verifiedAt()).isEqualTo(clock.instant());
    assertThat(events.eventsOfType(EmployerVerified.class))
        .containsExactly(new EmployerVerified(employer.id(), "MANUAL", clock.instant()));
    sync();
    assertThat(events.eventsOfType(EmployerVerified.class)).hasSize(1);
  }

  @Test
  void rejectionAfterReverificationMakesTheEmployerUnverified() {
    VerificationRequest r2 = revokedThenReverifiedInManualReview();

    new OfficerDecisionHandler<>(
            RejectVerificationCommand.class,
            RejectVerificationCommand::employerId,
            false,
            (r, c, now) -> r.reject(c.officerId(), c.reason(), now),
            employers,
            requests,
            events,
            clock)
        .handle(new RejectVerificationCommand(employer.id(), officer, "documents invalid"));
    sync();

    assertThat(employer.verificationStatus()).isEqualTo(VerificationStatus.UNVERIFIED);
    assertThat(employer.lastAppliedVerificationRequestId()).isEqualTo(r2.id());
  }
}
