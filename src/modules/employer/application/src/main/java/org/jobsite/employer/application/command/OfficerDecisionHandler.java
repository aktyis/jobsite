package org.jobsite.employer.application.command;

import java.time.Clock;
import java.time.Instant;
import java.util.Objects;
import java.util.function.Function;
import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.application.EventPublisher;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.employer.domain.model.Employer;
import org.jobsite.employer.domain.model.EmployerErrors;
import org.jobsite.employer.domain.model.EmployerStatus;
import org.jobsite.employer.domain.model.VerificationRequest;
import org.jobsite.employer.domain.repository.EmployerRepository;
import org.jobsite.employer.domain.repository.VerificationRequestRepository;

/**
 * One officer decision on the open request of an employer (package §10, S8): approve, reject (#49
 * in the same transaction), mark contacted, return to review. Approval reads the employer first and
 * refuses a non-active one (INV-03). Writes only the request.
 */
public final class OfficerDecisionHandler<C extends Command<Void>>
    implements CommandHandler<C, Void> {

  /** The decision applied to the open request. */
  @FunctionalInterface
  public interface Decision<C> {
    Result<Void> apply(VerificationRequest request, C command, Instant now);
  }

  private final Class<C> type;
  private final Function<C, EmployerId> employerOf;
  private final boolean needsActiveEmployer;
  private final Decision<C> decision;
  private final EmployerRepository employers;
  private final VerificationRequestRepository requests;
  private final EventPublisher events;
  private final Clock clock;

  public OfficerDecisionHandler(
      Class<C> type,
      Function<C, EmployerId> employerOf,
      boolean needsActiveEmployer,
      Decision<C> decision,
      EmployerRepository employers,
      VerificationRequestRepository requests,
      EventPublisher events,
      Clock clock) {
    this.type = Objects.requireNonNull(type, "type");
    this.employerOf = Objects.requireNonNull(employerOf, "employerOf");
    this.needsActiveEmployer = needsActiveEmployer;
    this.decision = Objects.requireNonNull(decision, "decision");
    this.employers = Objects.requireNonNull(employers, "employers");
    this.requests = Objects.requireNonNull(requests, "requests");
    this.events = Objects.requireNonNull(events, "events");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  @Override
  public Class<C> commandType() {
    return type;
  }

  @Override
  public Result<Void> handle(C c) {
    EmployerId id = employerOf.apply(c);
    Result<Employer> employer = Employers.load(employers, id);
    if (employer.isFailure()) {
      return Result.failure(employer.error());
    }
    if (needsActiveEmployer && employer.value().status() != EmployerStatus.ACTIVE) {
      return Result.failure(EmployerErrors.notActive());
    }
    VerificationRequest r = requests.findOpenByEmployer(id).orElse(null);
    if (r == null) {
      return Result.failure(EmployerErrors.verificationNotFound());
    }
    return decision
        .apply(r, c, clock.instant())
        .flatMap(v -> requests.save(r))
        .onSuccess(v -> DomainEvents.publish(events, r));
  }
}
