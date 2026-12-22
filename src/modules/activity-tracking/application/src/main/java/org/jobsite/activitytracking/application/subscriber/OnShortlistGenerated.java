package org.jobsite.activitytracking.application.subscriber;

import org.jobsite.activitytracking.application.command.TrackActivityService;
import org.jobsite.activitytracking.domain.model.SourceActivity;
import org.jobsite.matching.contracts.events.ShortlistGenerated;

/** Records {@code ShortlistGenerated} as an activity (package §5.4). */
public final class OnShortlistGenerated extends TrackingSubscriber<ShortlistGenerated> {

  public OnShortlistGenerated(TrackActivityService service) {
    super(ShortlistGenerated.class, "OnShortlistGenerated", service);
  }

  @Override
  protected SourceActivity translate(ShortlistGenerated e) {
    return new SourceActivity.ShortlistGenerated(e.employerId(), e.jobPostingId());
  }
}
