package org.jobsite.employer.application.subscriber;

import java.time.Clock;
import java.util.Objects;
import org.jobsite.buildingblocks.application.IntegrationEventHandler;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.domain.IdGenerator;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.employer.contracts.events.EmployerActivated;
import org.jobsite.employer.domain.model.EmployerErrors;
import org.jobsite.employer.domain.model.VerificationRequest;
import org.jobsite.employer.domain.model.VerificationRequestId;
import org.jobsite.employer.domain.repository.VerificationRequestRepository;

/** Own #20 → opens the first verification request (Saga §3.2 step 1); idempotent. */
public final class OnEmployerActivated implements IntegrationEventHandler<EmployerActivated> {

  private final VerificationRequestRepository requests;
  private final Clock clock;
  private final IdGenerator ids;

  public OnEmployerActivated(VerificationRequestRepository requests, Clock clock, IdGenerator ids) {
    this.requests = Objects.requireNonNull(requests, "requests");
    this.clock = Objects.requireNonNull(clock, "clock");
    this.ids = Objects.requireNonNull(ids, "ids");
  }

  @Override
  public Class<EmployerActivated> eventType() {
    return EmployerActivated.class;
  }

  @Override
  public String name() {
    return "employer.OnEmployerActivated";
  }

  @Override
  public Result<Void> handle(EventEnvelope<EmployerActivated> envelope) {
    var employerId = envelope.payload().employerId();
    // A re-delivered #20 after the first request closed must not open a second one (review S5);
    // later requests come only from the OWNER's re-verification.
    if (requests.findLatestByEmployer(employerId).isPresent()) {
      return Result.success();
    }
    Result<Void> added =
        requests.add(
            VerificationRequest.open(
                VerificationRequestId.newId(ids), employerId, clock.instant()));
    if (added.isFailure()
        && added.error().code().equals(EmployerErrors.verificationOpenExists().code())) {
      return Result.success();
    }
    return added;
  }
}
