package org.jobsite.activitytracking.application.subscriber;

import org.jobsite.activitytracking.application.command.TrackActivityService;
import org.jobsite.activitytracking.domain.model.SourceActivity;
import org.jobsite.partnerintegration.contracts.events.PartnerOnboarded;

/** Records {@code PartnerOnboarded} as an activity (package §5.4). */
public final class OnPartnerOnboarded extends TrackingSubscriber<PartnerOnboarded> {

  public OnPartnerOnboarded(TrackActivityService service) {
    super(PartnerOnboarded.class, "OnPartnerOnboarded", service);
  }

  @Override
  protected SourceActivity translate(PartnerOnboarded e) {
    return new SourceActivity.PartnerOnboarded(e.partnerId());
  }
}
