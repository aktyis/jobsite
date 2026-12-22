package org.jobsite.matching.application.subscriber;

import java.util.Objects;
import org.jobsite.buildingblocks.application.IntegrationEventHandler;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.jobseekerprofile.contracts.events.BehaviorConsentChanged;
import org.jobsite.matching.application.command.ChangeBehaviorConsent;
import org.jobsite.matching.application.command.ChangeBehaviorConsentHandler;

/** #47 BehaviorConsentChanged. */
public final class OnBehaviorConsentChanged
    implements IntegrationEventHandler<BehaviorConsentChanged> {

  public static final String NAME = Subscribers.PREFIX + "OnBehaviorConsentChanged";

  private final ChangeBehaviorConsentHandler handler;

  public OnBehaviorConsentChanged(ChangeBehaviorConsentHandler handler) {
    this.handler = Objects.requireNonNull(handler, "handler");
  }

  @Override
  public Class<BehaviorConsentChanged> eventType() {
    return BehaviorConsentChanged.class;
  }

  @Override
  public String name() {
    return NAME;
  }

  @Override
  public Result<Void> handle(EventEnvelope<BehaviorConsentChanged> envelope) {
    BehaviorConsentChanged e = envelope.payload();
    return Subscribers.outcome(
        handler.handle(
            new ChangeBehaviorConsent(e.jobSeekerId(), e.consentGiven(), e.changedAt())));
  }
}
