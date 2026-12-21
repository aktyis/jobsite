package org.jobsite.employer.application.command;

import java.time.Clock;
import java.util.Objects;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.application.EventPublisher;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.employer.domain.model.EmployerErrors;
import org.jobsite.employer.domain.model.VerificationRequest;
import org.jobsite.employer.domain.model.VerificationState;
import org.jobsite.employer.domain.repository.VerificationRequestRepository;

/** Records the registry checks; #21b on {@code MANUAL_REVIEW}; clears the lease (SAGA-EV-2). */
public final class RecordAutoCheckResultHandler
    implements CommandHandler<RecordAutoCheckResultCommand, VerificationState> {

  private final VerificationRequestRepository requests;
  private final EventPublisher events;
  private final Clock clock;

  public RecordAutoCheckResultHandler(
      VerificationRequestRepository requests, EventPublisher events, Clock clock) {
    this.requests = Objects.requireNonNull(requests, "requests");
    this.events = Objects.requireNonNull(events, "events");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  @Override
  public Class<RecordAutoCheckResultCommand> commandType() {
    return RecordAutoCheckResultCommand.class;
  }

  @Override
  public Result<VerificationState> handle(RecordAutoCheckResultCommand c) {
    VerificationRequest r = requests.findById(c.id()).orElse(null);
    if (r == null) {
      return Result.failure(EmployerErrors.verificationNotFound());
    }
    Result<VerificationState> state = r.recordAutoCheckResult(c.result(), clock.instant());
    if (state.isFailure()) {
      return state;
    }
    return requests
        .save(r)
        .map(v -> {
          DomainEvents.publish(events, r);
          return state.value();
        });
  }
}
