package org.jobsite.employer.application.command;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.UUID;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.testing.MutableClock;
import org.jobsite.buildingblocks.testing.SequentialIdGenerator;
import org.jobsite.employer.application.subscriber.OnEmployerActivated;
import org.jobsite.employer.contracts.events.EmployerActivated;
import org.jobsite.employer.domain.model.CheckOutcome;
import org.jobsite.employer.domain.model.RegistryCheckResult;
import org.jobsite.employer.domain.model.VerificationRequest;
import org.jobsite.employer.domain.model.VerificationRequestId;
import org.jobsite.employer.domain.model.VerificationState;
import org.junit.jupiter.api.Test;

/** SAGA-EV-1 and review S5: #20 opens the first request once, even when re-delivered later. */
class OnEmployerActivatedTest {

  private final Fixtures.Requests requests = new Fixtures.Requests();
  private final MutableClock clock = new MutableClock(Fixtures.T0);
  private final OnEmployerActivated handler =
      new OnEmployerActivated(requests, clock, new SequentialIdGenerator());
  private final EmployerId employerId = new EmployerId(UUID.randomUUID());

  private EventEnvelope<EmployerActivated> event() {
    return new EventEnvelope<>(
        UUID.randomUUID(),
        "employer.EmployerActivated",
        1,
        Fixtures.T0,
        "Employer",
        employerId.value().toString(),
        UUID.randomUUID(),
        null,
        new EmployerActivated(employerId, Fixtures.T0));
  }

  @Test
  void opensOneAutoCheckRequest() {
    assertThat(handler.handle(event()).isSuccess()).isTrue();

    assertThat(requests.byId.values())
        .singleElement()
        .satisfies(r -> {
          assertThat(r.employerId()).isEqualTo(employerId);
          assertThat(r.state()).isEqualTo(VerificationState.AUTO_CHECK_PENDING);
        });
  }

  @Test
  void aRedeliveryWhileTheRequestIsOpenAddsNothing() {
    handler.handle(event());

    assertThat(handler.handle(event()).isSuccess()).isTrue();
    assertThat(requests.byId).hasSize(1);
  }

  @Test
  void aRedeliveryAfterTheRequestClosedDoesNotReopenVerification() {
    VerificationRequest closed =
        VerificationRequest.open(
            new VerificationRequestId(UUID.randomUUID()), employerId, Fixtures.T0);
    closed.recordAutoCheckResult(
        new RegistryCheckResult(
            CheckOutcome.MATCH, CheckOutcome.MATCH, CheckOutcome.MATCH, Fixtures.T0),
        Fixtures.T0);
    assertThat(closed.state().isOpen()).isFalse();
    requests.add(closed);
    clock.advance(Duration.ofHours(1));

    assertThat(handler.handle(event()).isSuccess()).isTrue();
    assertThat(requests.byId).containsOnlyKeys(closed.id());
  }

  @Test
  void aConcurrentDeliveryThatLosesTheInsertRaceSucceeds() {
    requests.hideFromReads = true;
    requests.failAdd = org.jobsite.employer.domain.model.EmployerErrors.verificationOpenExists();

    org.jobsite.buildingblocks.domain.Result<Void> r = handler.handle(event());

    assertThat(r).isNotNull();
    assertThat(r.isSuccess()).isTrue();
  }

  @Test
  void anyOtherInsertFailureIsReturnedForARetry() {
    org.jobsite.buildingblocks.domain.Error down =
        org.jobsite.buildingblocks.domain.Error.unavailable("EMPLOYER_STORE_DOWN", "down");
    requests.failAdd = down;

    org.jobsite.buildingblocks.domain.Result<Void> r = handler.handle(event());

    assertThat(r.isFailure()).isTrue();
    assertThat(r.error()).isEqualTo(down);
  }
}
