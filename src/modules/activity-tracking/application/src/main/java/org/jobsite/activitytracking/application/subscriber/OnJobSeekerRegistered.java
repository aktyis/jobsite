package org.jobsite.activitytracking.application.subscriber;

import org.jobsite.activitytracking.application.command.TrackActivityService;
import org.jobsite.activitytracking.domain.model.SourceActivity;
import org.jobsite.jobseekerprofile.contracts.events.JobSeekerRegistered;

/** Records {@code JobSeekerRegistered} as an activity (package §5.4). */
public final class OnJobSeekerRegistered extends TrackingSubscriber<JobSeekerRegistered> {

  public OnJobSeekerRegistered(TrackActivityService service) {
    super(JobSeekerRegistered.class, "OnJobSeekerRegistered", service);
  }

  @Override
  protected SourceActivity translate(JobSeekerRegistered e) {
    return new SourceActivity.SeekerRegistered(e.jobSeekerId());
  }
}
