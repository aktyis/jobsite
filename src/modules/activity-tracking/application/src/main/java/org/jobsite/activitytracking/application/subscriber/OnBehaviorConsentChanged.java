package org.jobsite.activitytracking.application.subscriber;

import java.util.Objects;
import org.jobsite.activitytracking.application.command.RecordConsentService;
import org.jobsite.buildingblocks.application.IntegrationEventHandler;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.jobseekerprofile.contracts.events.BehaviorConsentChanged;

/** Mirrors #47 into the consent projection ({@code RecordConsent}, INV-BC10-09). */
public final class OnBehaviorConsentChanged
    implements IntegrationEventHandler<BehaviorConsentChanged> {

  private final RecordConsentService service;

  public OnBehaviorConsentChanged(RecordConsentService service) {
    this.service = Objects.requireNonNull(service, "service");
  }

  @Override
  public Class<BehaviorConsentChanged> eventType() {
    return BehaviorConsentChanged.class;
  }

  /** Name fixed by the plan (rule 4); the class is named On... for N03. */
  @Override
  public String name() {
    return TrackingSubscriber.PREFIX + "BehaviorConsentChangedSubscriber";
  }

  @Override
  public Result<Void> handle(EventEnvelope<BehaviorConsentChanged> envelope) {
    BehaviorConsentChanged e = envelope.payload();
    return service.record(e.jobSeekerId(), e.consentGiven(), e.changedAt(), envelope.eventId());
  }
}
