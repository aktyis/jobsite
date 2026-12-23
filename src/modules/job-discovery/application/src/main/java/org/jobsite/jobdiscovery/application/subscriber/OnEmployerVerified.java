package org.jobsite.jobdiscovery.application.subscriber;

import java.util.Objects;
import org.jobsite.buildingblocks.application.IntegrationEventHandler;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.employer.contracts.events.EmployerVerified;

/** #21a EmployerVerified. */
public final class OnEmployerVerified implements IntegrationEventHandler<EmployerVerified> {

  public static final String NAME = Subscribers.PREFIX + "OnEmployerVerified";

  private final EmployerListingHandler handler;

  public OnEmployerVerified(EmployerListingHandler handler) {
    this.handler = Objects.requireNonNull(handler, "handler");
  }

  @Override
  public Class<EmployerVerified> eventType() {
    return EmployerVerified.class;
  }

  @Override
  public String name() {
    return NAME;
  }

  @Override
  public Result<Void> handle(EventEnvelope<EmployerVerified> envelope) {
    return handler.setBadge(envelope.payload().employerId(), true, envelope.occurredAt());
  }
}
