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
import org.jobsite.employer.domain.repository.EmployerRepository;

/**
 * One back-office action on an employer through BC-14 (package §10, S9): deactivate, ban (#21d),
 * reinstate (#51), revoke the verification (#50).
 */
public final class AdminActionHandler<C extends Command<Void>> implements CommandHandler<C, Void> {

  /** The change applied to the employer. */
  @FunctionalInterface
  public interface Action<C> {
    Result<Void> apply(Employer employer, C command, Instant now);
  }

  private final Class<C> type;
  private final Function<C, EmployerId> employerOf;
  private final Action<C> action;
  private final EmployerRepository employers;
  private final EventPublisher events;
  private final Clock clock;

  public AdminActionHandler(
      Class<C> type,
      Function<C, EmployerId> employerOf,
      Action<C> action,
      EmployerRepository employers,
      EventPublisher events,
      Clock clock) {
    this.type = Objects.requireNonNull(type, "type");
    this.employerOf = Objects.requireNonNull(employerOf, "employerOf");
    this.action = Objects.requireNonNull(action, "action");
    this.employers = Objects.requireNonNull(employers, "employers");
    this.events = Objects.requireNonNull(events, "events");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  @Override
  public Class<C> commandType() {
    return type;
  }

  @Override
  public Result<Void> handle(C c) {
    Result<Employer> loaded = Employers.load(employers, employerOf.apply(c));
    if (loaded.isFailure()) {
      return Result.failure(loaded.error());
    }
    Employer e = loaded.value();
    return action
        .apply(e, c, clock.instant())
        .flatMap(v -> employers.save(e))
        .onSuccess(v -> DomainEvents.publish(events, e));
  }
}
