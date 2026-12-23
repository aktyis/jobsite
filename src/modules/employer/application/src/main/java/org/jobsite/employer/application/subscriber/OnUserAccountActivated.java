package org.jobsite.employer.application.subscriber;

import java.time.Clock;
import java.time.Duration;
import java.util.Objects;
import org.jobsite.buildingblocks.application.EventPublisher;
import org.jobsite.buildingblocks.application.IntegrationEventHandler;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.employer.application.command.DomainEvents;
import org.jobsite.employer.domain.model.Employer;
import org.jobsite.employer.domain.model.EmployerErrors;
import org.jobsite.employer.domain.model.EmployerStatus;
import org.jobsite.employer.domain.model.MembershipRole;
import org.jobsite.employer.domain.repository.EmployerRepository;
import org.jobsite.identityaccess.contracts.events.AccountType;
import org.jobsite.identityaccess.contracts.events.UserAccountActivated;

/**
 * #45 → activates the employer of the owner account (package §9.1, Q-BC05-P07). Idempotent: an
 * ACTIVE employer is a no-op; a deactivated or banned one is acknowledged without change.
 */
public final class OnUserAccountActivated implements IntegrationEventHandler<UserAccountActivated> {

  /** A fresh event for an unknown owner is retried for this long (registration race). */
  static final Duration RETRY_WINDOW = Duration.ofMinutes(2);

  private static final System.Logger LOG = System.getLogger(OnUserAccountActivated.class.getName());

  private final EmployerRepository employers;
  private final EventPublisher events;
  private final Clock clock;

  public OnUserAccountActivated(EmployerRepository employers, EventPublisher events, Clock clock) {
    this.employers = Objects.requireNonNull(employers, "employers");
    this.events = Objects.requireNonNull(events, "events");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  @Override
  public Class<UserAccountActivated> eventType() {
    return UserAccountActivated.class;
  }

  @Override
  public String name() {
    return "employer.UserAccountActivatedHandler";
  }

  @Override
  public Result<Void> handle(EventEnvelope<UserAccountActivated> envelope) {
    UserAccountActivated event = envelope.payload();
    if (event.accountType() != AccountType.EMPLOYER) {
      return Result.success();
    }
    Employer e = employers.findByMemberUserAccountId(event.userAccountId()).orElse(null);
    if (e == null) {
      if (envelope.occurredAt().plus(RETRY_WINDOW).isAfter(clock.instant())) {
        return Result.failure(EmployerErrors.ownerNotFoundYet());
      }
      LOG.log(
          System.Logger.Level.WARNING,
          "UserAccountActivated for account {0}: no employer, acknowledged",
          event.userAccountId());
      return Result.success();
    }
    boolean owner =
        e.membershipOf(event.userAccountId())
            .map(m -> m.role() == MembershipRole.OWNER)
            .orElse(false);
    if (!owner || e.status() == EmployerStatus.ACTIVE) {
      // Only the OWNER's activation activates the employer (review N2).
      return Result.success();
    }
    if (e.status() != EmployerStatus.PENDING_ACTIVATION) {
      LOG.log(
          System.Logger.Level.WARNING,
          "UserAccountActivated for employer {0} in status {1}: acknowledged without change",
          e.id(),
          e.status());
      return Result.success();
    }
    return e.activate(clock.instant())
        .flatMap(v -> employers.save(e))
        .onSuccess(v -> DomainEvents.publish(events, e));
  }
}
