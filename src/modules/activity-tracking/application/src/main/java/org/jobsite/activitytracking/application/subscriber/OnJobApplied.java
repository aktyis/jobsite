package org.jobsite.activitytracking.application.subscriber;

import org.jobsite.activitytracking.application.command.TrackActivityService;
import org.jobsite.activitytracking.domain.model.SourceActivity;
import org.jobsite.applicationtracking.contracts.events.JobApplied;

/** Records {@code JobApplied} as an activity (package §5.4). */
public final class OnJobApplied extends TrackingSubscriber<JobApplied> {

  public OnJobApplied(TrackActivityService service) {
    super(JobApplied.class, "OnJobApplied", service);
  }

  @Override
  protected SourceActivity translate(JobApplied e) {
    return new SourceActivity.JobApplied(e.jobSeekerId(), e.jobPostingId());
  }
}
