package org.jobsite.activitytracking.application.subscriber;

import org.jobsite.activitytracking.application.command.TrackActivityService;
import org.jobsite.activitytracking.domain.model.SourceActivity;
import org.jobsite.jobdiscovery.contracts.events.JobViewed;

/** Records {@code JobViewed} as an activity (package §5.4). */
public final class OnJobViewed extends TrackingSubscriber<JobViewed> {

  public OnJobViewed(TrackActivityService service) {
    super(JobViewed.class, "OnJobViewed", service);
  }

  @Override
  protected SourceActivity translate(JobViewed e) {
    return new SourceActivity.JobViewed(
        e.viewerId(),
        e.guestSessionId() == null ? null : e.guestSessionId().toString(),
        e.jobPostingId());
  }
}
