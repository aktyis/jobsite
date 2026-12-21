package org.jobsite.employer.application.command;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.jobsite.buildingblocks.application.EventPublisher;
import org.jobsite.buildingblocks.contracts.IntegrationEvent;
import org.jobsite.buildingblocks.domain.AggregateRoot;
import org.jobsite.buildingblocks.domain.DomainEvent;
import org.jobsite.employer.contracts.events.EmployerActivated;
import org.jobsite.employer.contracts.events.EmployerDeactivated;
import org.jobsite.employer.contracts.events.EmployerProfileUpdated;
import org.jobsite.employer.contracts.events.EmployerReactivated;
import org.jobsite.employer.contracts.events.EmployerRegistered;
import org.jobsite.employer.contracts.events.EmployerVerificationFailed;
import org.jobsite.employer.contracts.events.EmployerVerificationRejected;
import org.jobsite.employer.contracts.events.EmployerVerificationRevoked;
import org.jobsite.employer.contracts.events.EmployerVerified;
import org.jobsite.employer.domain.event.EmployerEvent;

/** Publishes the domain events of a saved aggregate as {@code contracts.events} (package §8.1). */
public final class DomainEvents {

  private DomainEvents() {}

  /** Pulls the aggregate's events and publishes the mapped integration events. */
  public static void publish(EventPublisher publisher, AggregateRoot<?> aggregate) {
    List<IntegrationEvent> out = new ArrayList<>();
    for (DomainEvent e : aggregate.pullDomainEvents()) {
      map(e).ifPresent(out::add);
    }
    publisher.publishAll(out);
  }

  static Optional<IntegrationEvent> map(DomainEvent event) {
    if (!(event instanceof EmployerEvent e)) {
      return Optional.empty();
    }
    IntegrationEvent mapped =
        switch (e) {
          case EmployerEvent.Registered r -> new EmployerRegistered(r.employerId(), r.occurredAt());
          case EmployerEvent.Activated a -> new EmployerActivated(a.employerId(), a.occurredAt());
          case EmployerEvent.ProfileChanged p ->
              new EmployerProfileUpdated(p.employerId(), p.changedFields());
          case EmployerEvent.Verified v ->
              new EmployerVerified(v.employerId(), v.method().name(), v.occurredAt());
          case EmployerEvent.Deactivated d -> new EmployerDeactivated(d.employerId(), d.reason());
          case EmployerEvent.Reinstated r ->
              new EmployerReactivated(r.employerId(), r.occurredAt());
          case EmployerEvent.VerificationRevoked r ->
              new EmployerVerificationRevoked(r.employerId(), r.reason(), r.occurredAt());
          case EmployerEvent.AutoCheckFailed f ->
              new EmployerVerificationFailed(f.employerId(), f.reason());
          case EmployerEvent.VerificationRejected r ->
              new EmployerVerificationRejected(r.employerId(), r.reason(), r.occurredAt());
          case EmployerEvent.MemberAdded m -> null;
          case EmployerEvent.MemberRemoved m -> null;
        };
    return Optional.ofNullable(mapped);
  }
}
