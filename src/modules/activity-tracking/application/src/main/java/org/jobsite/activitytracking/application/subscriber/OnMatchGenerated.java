package org.jobsite.activitytracking.application.subscriber;

import org.jobsite.activitytracking.application.command.TrackActivityService;
import org.jobsite.activitytracking.domain.model.SourceActivity;
import org.jobsite.matching.contracts.events.MatchGenerated;

/** Records {@code MatchGenerated} as an activity (package §5.4). */
public final class OnMatchGenerated extends TrackingSubscriber<MatchGenerated> {

  public OnMatchGenerated(TrackActivityService service) {
    super(MatchGenerated.class, "OnMatchGenerated", service);
  }

  @Override
  protected SourceActivity translate(MatchGenerated e) {
    return new SourceActivity.MatchGenerated(e.jobSeekerId(), e.jobPostingId());
  }
}
