package org.jobsite.activitytracking.application.subscriber;

import org.jobsite.activitytracking.application.command.TrackActivityService;
import org.jobsite.activitytracking.domain.model.SourceActivity;
import org.jobsite.jobdiscovery.contracts.events.JobSaved;

/** Records {@code JobSaved} as an activity (package §5.4). */
public final class OnJobSaved extends TrackingSubscriber<JobSaved> {

  public OnJobSaved(TrackActivityService service) {
    super(JobSaved.class, "OnJobSaved", service);
  }

  @Override
  protected SourceActivity translate(JobSaved e) {
    return new SourceActivity.JobSaved(e.jobSeekerId(), e.jobPostingId());
  }
}
