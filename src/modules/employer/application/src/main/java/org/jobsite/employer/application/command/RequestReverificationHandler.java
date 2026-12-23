package org.jobsite.employer.application.command;

import java.time.Clock;
import java.util.Objects;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.IdGenerator;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.employer.domain.model.Employer;
import org.jobsite.employer.domain.model.EmployerErrors;
import org.jobsite.employer.domain.model.EmployerStatus;
import org.jobsite.employer.domain.model.VerificationRequest;
import org.jobsite.employer.domain.model.VerificationRequestId;
import org.jobsite.employer.domain.model.VerificationStatus;
import org.jobsite.employer.domain.repository.EmployerRepository;
import org.jobsite.employer.domain.repository.VerificationRequestRepository;

/**
 * OWNER asks again after {@code UNVERIFIED}/{@code REVOKED}: opens a request only; the employer
 * follows through the separate sync (Q-BC05-P02, one aggregate per transaction).
 */
public final class RequestReverificationHandler
    implements CommandHandler<RequestReverificationCommand, VerificationRequestId> {

  private final EmployerRepository employers;
  private final VerificationRequestRepository requests;
  private final Clock clock;
  private final IdGenerator ids;

  public RequestReverificationHandler(
      EmployerRepository employers,
      VerificationRequestRepository requests,
      Clock clock,
      IdGenerator ids) {
    this.employers = Objects.requireNonNull(employers, "employers");
    this.requests = Objects.requireNonNull(requests, "requests");
    this.clock = Objects.requireNonNull(clock, "clock");
    this.ids = Objects.requireNonNull(ids, "ids");
  }

  @Override
  public Class<RequestReverificationCommand> commandType() {
    return RequestReverificationCommand.class;
  }

  @Override
  public Result<VerificationRequestId> handle(RequestReverificationCommand c) {
    Result<Employer> loaded = Employers.loadAsOwner(employers, c.id(), c.actor());
    if (loaded.isFailure()) {
      return Result.failure(loaded.error());
    }
    Employer e = loaded.value();
    if (e.status() != EmployerStatus.ACTIVE) {
      return Result.failure(EmployerErrors.notActive());
    }
    if (e.verificationStatus() == VerificationStatus.VERIFIED) {
      return Result.failure(EmployerErrors.alreadyVerified());
    }
    if (requests.findOpenByEmployer(e.id()).isPresent()) {
      return Result.failure(EmployerErrors.verificationOpenExists());
    }
    VerificationRequest r =
        VerificationRequest.open(VerificationRequestId.newId(ids), e.id(), clock.instant());
    return requests.add(r).map(v -> r.id());
  }
}
