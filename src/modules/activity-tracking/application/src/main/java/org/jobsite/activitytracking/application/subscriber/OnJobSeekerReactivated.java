package org.jobsite.activitytracking.application.subscriber;

import org.jobsite.activitytracking.application.command.TrackActivityService;
import org.jobsite.activitytracking.domain.model.SourceActivity;
import org.jobsite.jobseekerprofile.contracts.events.JobSeekerReactivated;

/** Records {@code JobSeekerReactivated} as an activity (package §5.4). */
public final class OnJobSeekerReactivated extends TrackingSubscriber<JobSeekerReactivated> {

  public OnJobSeekerReactivated(TrackActivityService service) {
    super(JobSeekerReactivated.class, "OnJobSeekerReactivated", service);
  }

  @Override
  protected SourceActivity translate(JobSeekerReactivated e) {
    return new SourceActivity.SeekerReactivated(e.jobSeekerId(), e.byAdmin());
  }
}
