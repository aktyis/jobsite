package org.jobsite.employer.application.command;

import java.time.Clock;
import java.util.Objects;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.application.EventPublisher;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.employer.domain.model.Employer;
import org.jobsite.employer.domain.model.VerificationRequest;
import org.jobsite.employer.domain.policy.EmployerVerificationAlignment;
import org.jobsite.employer.domain.repository.EmployerRepository;
import org.jobsite.employer.domain.repository.VerificationRequestRepository;

/**
 * Reads the latest request (read only) and writes only the {@code Employer} (Saga §3.2 step 4):
 * #21a when it becomes {@code VERIFIED}; a repeat changes and publishes nothing.
 */
public final class SyncEmployerVerificationStatusHandler
    implements CommandHandler<SyncEmployerVerificationStatusCommand, Void> {

  private final EmployerRepository employers;
  private final VerificationRequestRepository requests;
  private final EventPublisher events;
  private final Clock clock;

  public SyncEmployerVerificationStatusHandler(
      EmployerRepository employers,
      VerificationRequestRepository requests,
      EventPublisher events,
      Clock clock) {
    this.employers = Objects.requireNonNull(employers, "employers");
    this.requests = Objects.requireNonNull(requests, "requests");
    this.events = Objects.requireNonNull(events, "events");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  @Override
  public Class<SyncEmployerVerificationStatusCommand> commandType() {
    return SyncEmployerVerificationStatusCommand.class;
  }

  @Override
  public Result<Void> handle(SyncEmployerVerificationStatusCommand c) {
    Result<Employer> loaded = Employers.load(employers, c.employerId());
    if (loaded.isFailure()) {
      return loaded.map(e -> null);
    }
    Employer e = loaded.value();
    VerificationRequest latest = requests.findLatestByEmployer(c.employerId()).orElse(null);
    if (latest == null || !EmployerVerificationAlignment.align(e, latest, clock.instant())) {
      return Result.success();
    }
    return employers.save(e).onSuccess(v -> DomainEvents.publish(events, e));
  }
}
