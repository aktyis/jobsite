package org.jobsite.activitytracking.application.subscriber;

import org.jobsite.activitytracking.application.command.TrackActivityService;
import org.jobsite.activitytracking.domain.model.SourceActivity;
import org.jobsite.jobposting.contracts.events.JobPublished;
import org.jobsite.jobposting.contracts.events.PostingSourceType;

/** Records {@code JobPublished} as an activity (package §5.4). */
public final class OnJobPublished extends TrackingSubscriber<JobPublished> {

  public OnJobPublished(TrackActivityService service) {
    super(JobPublished.class, "OnJobPublished", service);
  }

  @Override
  protected SourceActivity translate(JobPublished e) {
    return new SourceActivity.JobPublished(
        e.jobPostingId(), e.employerId(), e.postingSource() == PostingSourceType.PARTNER);
  }
}
