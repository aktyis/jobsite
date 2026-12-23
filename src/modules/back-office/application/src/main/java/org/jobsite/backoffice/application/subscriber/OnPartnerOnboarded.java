package org.jobsite.backoffice.application.subscriber;

import org.jobsite.backoffice.domain.model.OnboardedPartnerEntry;
import org.jobsite.backoffice.domain.repository.OnboardedPartnerRepository;
import org.jobsite.buildingblocks.application.IntegrationEventHandler;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.partnerintegration.contracts.events.PartnerOnboarded;

/** #34: remembers the partner so an admin can find it and approve it. */
public final class OnPartnerOnboarded implements IntegrationEventHandler<PartnerOnboarded> {

  public static final String NAME = "back-office.OnPartnerOnboarded";

  private final OnboardedPartnerRepository partners;

  public OnPartnerOnboarded(OnboardedPartnerRepository partners) {
    this.partners = partners;
  }

  @Override
  public Class<PartnerOnboarded> eventType() {
    return PartnerOnboarded.class;
  }

  @Override
  public String name() {
    return NAME;
  }

  @Override
  public Result<Void> handle(EventEnvelope<PartnerOnboarded> envelope) {
    PartnerOnboarded e = envelope.payload();
    partners.insertIfAbsent(
        new OnboardedPartnerEntry(e.partnerId(), e.organizationName(), envelope.occurredAt()));
    return Result.success();
  }
}
