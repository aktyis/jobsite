package org.jobsite.applicationtracking.application.command;

import java.util.List;
import org.jobsite.applicationtracking.contracts.events.ApplicationStatusChanged;
import org.jobsite.applicationtracking.contracts.events.CandidateHired;
import org.jobsite.applicationtracking.contracts.events.JobApplied;
import org.jobsite.applicationtracking.domain.event.ApplicationStatusChangedDomainEvent;
import org.jobsite.applicationtracking.domain.event.ApplicationSubmitted;
import org.jobsite.applicationtracking.domain.event.CandidateHiredDomainEvent;
import org.jobsite.applicationtracking.domain.model.Application;
import org.jobsite.buildingblocks.application.EventPublisher;
import org.jobsite.buildingblocks.contracts.IntegrationEvent;
import org.jobsite.buildingblocks.domain.DomainEvent;

/**
 * Maps the domain events of an aggregate to the integration events #40, #41, #42 and writes them to
 * the outbox in raise order (the aggregate never builds an integration event, R10).
 */
final class ApplicationEvents {

  private ApplicationEvents() {}

  /** Publishes what the aggregate raised; returns whether there was anything. */
  static boolean publish(EventPublisher events, Application application) {
    List<DomainEvent> raised = application.pullDomainEvents();
    for (DomainEvent event : raised) {
      events.publish(map(event));
    }
    return !raised.isEmpty();
  }

  private static IntegrationEvent map(DomainEvent event) {
    if (event instanceof ApplicationSubmitted e) {
      return new JobApplied(
          e.applicationId().value(), e.jobSeekerId(), e.jobPostingId(), e.employerId());
    }
    if (event instanceof ApplicationStatusChangedDomainEvent e) {
      return new ApplicationStatusChanged(
          e.applicationId().value(),
          e.from().name(),
          e.to().name(),
          e.jobSeekerId(),
          e.jobPostingId(),
          e.employerId());
    }
    if (event instanceof CandidateHiredDomainEvent e) {
      return new CandidateHired(
          e.applicationId().value(), e.jobSeekerId(), e.jobPostingId(), e.occurredAt());
    }
    throw new IllegalStateException("unmapped domain event " + event.getClass().getName());
  }
}
