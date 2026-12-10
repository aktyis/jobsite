package org.jobsite.employer.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.employer.acceptance.support.ResultAssertions.assertSuccess;

import java.time.Duration;
import java.time.Instant;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.domain.ErrorKind;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.employer.acceptance.support.EmployerHarness;
import org.jobsite.employer.acceptance.support.EmployerHarness.Registered;
import org.jobsite.employer.contracts.events.EmployerActivated;
import org.jobsite.employer.domain.model.EmployerStatus;
import org.jobsite.employer.domain.model.VerificationStatus;
import org.jobsite.identityaccess.contracts.events.AccountType;
import org.jobsite.identityaccess.contracts.events.UserAccountActivated;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** Slice S2 — ActivateEmployerAccount on #45 (package §8.2, §14.1 steps 1–2). */
@Tag("BC-05")
class ActivationAcceptanceTest {

  private final EmployerHarness h = new EmployerHarness();

  @Test
  @DisplayName(
      "T-BC05-A04 AC-BC05-06 #45 EMPLOYER for the owner, delivered twice: employer ACTIVE + verificationStatus PENDING, exactly one EmployerActivated(E, activatedAt)")
  void activatesOnce() {
    Registered r = h.givenRegistered("C-1001");
    h.clock.advance(Duration.ofMinutes(3));
    Instant activationTime = h.clock.instant();
    EventEnvelope<UserAccountActivated> envelope =
        h.userAccountActivated(r.owner(), AccountType.EMPLOYER);

    assertSuccess(h.deliverActivation(envelope));
    assertSuccess(h.deliverActivation(envelope));

    assertThat(h.employer(r.employerId()).status()).isEqualTo(EmployerStatus.ACTIVE);
    assertThat(h.employer(r.employerId()).verificationStatus())
        .isEqualTo(VerificationStatus.PENDING);
    assertThat(h.events(EmployerActivated.class, r.employerId()))
        .containsExactly(new EmployerActivated(r.employerId(), activationTime));
  }

  @Test
  @DisplayName(
      "T-BC05-A05 #45 with accountType SEEKER is ignored (Success, no change, no event), even for the owner's account id")
  void seekerIgnored() {
    Registered r = h.givenRegistered("C-1002");
    h.events.clear();

    assertSuccess(h.deliverActivation(h.userAccountActivated(r.owner(), AccountType.SEEKER)));
    assertSuccess(h.deliverActivation(h.userAccountActivated(h.newUser(), AccountType.SEEKER)));

    assertThat(h.employer(r.employerId()).status()).isEqualTo(EmployerStatus.PENDING_ACTIVATION);
    assertThat(h.events.events()).isEmpty();
  }

  @Test
  @DisplayName(
      "Q-BC05-P07 #45 EMPLOYER for an unknown owner: a fresh event fails with kind UNAVAILABLE (inbox retry); once the event is older than 2 minutes it is acknowledged (Success) without any event")
  void unknownOwnerRetriedThenAcknowledged() {
    EventEnvelope<UserAccountActivated> envelope =
        h.userAccountActivated(h.newUser(), AccountType.EMPLOYER);

    Result<Void> fresh = h.deliverActivation(envelope);
    assertThat(fresh.isFailure()).isTrue();
    assertThat(fresh.error().kind()).isEqualTo(ErrorKind.UNAVAILABLE);

    h.clock.advance(Duration.ofMinutes(3));
    assertSuccess(h.deliverActivation(envelope));
    assertThat(h.events.events()).isEmpty();
  }

  @Test
  @DisplayName(
      "Q-BC05-P07 a #45 redelivered after the employer was deactivated is acknowledged (Success): no reactivation, no event")
  void redeliveryAfterDeactivation() {
    Registered r = h.givenActive("C-1003");
    assertSuccess(h.adminCommands.deactivate(r.employerId(), EmployerHarness.ADMIN, "fraud"));
    h.events.clear();

    assertSuccess(h.deliverActivation(h.userAccountActivated(r.owner(), AccountType.EMPLOYER)));

    assertThat(h.employer(r.employerId()).status()).isEqualTo(EmployerStatus.DEACTIVATED);
    assertThat(h.events.events()).isEmpty();
  }
}
