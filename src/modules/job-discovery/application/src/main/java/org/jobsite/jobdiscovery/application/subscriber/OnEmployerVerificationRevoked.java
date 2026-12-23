package org.jobsite.jobdiscovery.application.subscriber;

import java.util.Objects;
import org.jobsite.buildingblocks.application.IntegrationEventHandler;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.employer.contracts.events.EmployerVerificationRevoked;

/** #50 EmployerVerificationRevoked. */
public final class OnEmployerVerificationRevoked
    implements IntegrationEventHandler<EmployerVerificationRevoked> {

  public static final String NAME = Subscribers.PREFIX + "OnEmployerVerificationRevoked";

  private final EmployerListingHandler handler;

  public OnEmployerVerificationRevoked(EmployerListingHandler handler) {
    this.handler = Objects.requireNonNull(handler, "handler");
  }

  @Override
  public Class<EmployerVerificationRevoked> eventType() {
    return EmployerVerificationRevoked.class;
  }

  @Override
  public String name() {
    return NAME;
  }

  @Override
  public Result<Void> handle(EventEnvelope<EmployerVerificationRevoked> envelope) {
    return handler.setBadge(envelope.payload().employerId(), false, envelope.occurredAt());
  }
}
