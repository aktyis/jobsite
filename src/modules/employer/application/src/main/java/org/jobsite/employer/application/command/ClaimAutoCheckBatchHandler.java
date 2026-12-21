package org.jobsite.employer.application.command;

import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.employer.domain.model.VerificationRequest;
import org.jobsite.employer.domain.repository.EmployerRepository;
import org.jobsite.employer.domain.repository.VerificationRequestRepository;

/**
 * Leases the next requests and returns what the registry check needs; committed before any registry
 * call (Q-BC05-P03), so the worker never re-reads a request before the call.
 */
public final class ClaimAutoCheckBatchHandler
    implements CommandHandler<ClaimAutoCheckBatchCommand, List<ClaimedAutoCheck>> {

  private final VerificationRequestRepository requests;
  private final EmployerRepository employers;
  private final int batch;
  private final Duration lease;
  private final Clock clock;

  public ClaimAutoCheckBatchHandler(
      VerificationRequestRepository requests,
      EmployerRepository employers,
      int batch,
      Duration lease,
      Clock clock) {
    this.requests = Objects.requireNonNull(requests, "requests");
    this.employers = Objects.requireNonNull(employers, "employers");
    this.batch = batch;
    this.lease = Objects.requireNonNull(lease, "lease");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  @Override
  public Class<ClaimAutoCheckBatchCommand> commandType() {
    return ClaimAutoCheckBatchCommand.class;
  }

  @Override
  public Result<List<ClaimedAutoCheck>> handle(ClaimAutoCheckBatchCommand c) {
    List<ClaimedAutoCheck> claimed = new ArrayList<>();
    for (VerificationRequest r : requests.claimAutoCheckBatch(batch, clock.instant(), lease)) {
      employers
          .findById(r.employerId())
          .ifPresent(e ->
              claimed.add(
                  new ClaimedAutoCheck(
                      r.id(), r.employerId(), e.companyIdentity(), e.contact().mobile())));
    }
    return Result.success(claimed);
  }
}
