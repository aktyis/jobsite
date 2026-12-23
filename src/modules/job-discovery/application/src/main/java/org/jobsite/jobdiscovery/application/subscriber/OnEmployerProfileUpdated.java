package org.jobsite.jobdiscovery.application.subscriber;

import java.util.Objects;
import org.jobsite.buildingblocks.application.IntegrationEventHandler;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.employer.contracts.events.EmployerProfileUpdated;

/** #21c EmployerProfileUpdated. */
public final class OnEmployerProfileUpdated
    implements IntegrationEventHandler<EmployerProfileUpdated> {

  public static final String NAME = Subscribers.PREFIX + "OnEmployerProfileUpdated";

  private final EmployerListingHandler handler;

  public OnEmployerProfileUpdated(EmployerListingHandler handler) {
    this.handler = Objects.requireNonNull(handler, "handler");
  }

  @Override
  public Class<EmployerProfileUpdated> eventType() {
    return EmployerProfileUpdated.class;
  }

  @Override
  public String name() {
    return NAME;
  }

  @Override
  public Result<Void> handle(EventEnvelope<EmployerProfileUpdated> envelope) {
    return handler.refresh(envelope.payload().employerId(), envelope.occurredAt());
  }
}
