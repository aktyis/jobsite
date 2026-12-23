package org.jobsite.activitytracking.application.subscriber;

import org.jobsite.activitytracking.application.command.TrackActivityService;
import org.jobsite.activitytracking.domain.model.SourceActivity;
import org.jobsite.applicationtracking.contracts.events.ApplicationStatusChanged;

/** Records {@code ApplicationStatusChanged} as an activity (package §5.4). */
public final class OnApplicationStatusChanged extends TrackingSubscriber<ApplicationStatusChanged> {

  public OnApplicationStatusChanged(TrackActivityService service) {
    super(ApplicationStatusChanged.class, "OnApplicationStatusChanged", service);
  }

  @Override
  protected SourceActivity translate(ApplicationStatusChanged e) {
    return new SourceActivity.ApplicationStatusChanged(
        e.applicationId(), e.newStatus(), e.jobSeekerId(), e.jobPostingId(), e.employerId());
  }
}
