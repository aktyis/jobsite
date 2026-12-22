package org.jobsite.activitytracking.application.subscriber;

import org.jobsite.activitytracking.application.command.TrackActivityService;
import org.jobsite.activitytracking.domain.model.SourceActivity;
import org.jobsite.employer.contracts.events.EmployerRegistered;

/** Records {@code EmployerRegistered} as an activity (package §5.4). */
public final class OnEmployerRegistered extends TrackingSubscriber<EmployerRegistered> {

  public OnEmployerRegistered(TrackActivityService service) {
    super(EmployerRegistered.class, "OnEmployerRegistered", service);
  }

  @Override
  protected SourceActivity translate(EmployerRegistered e) {
    return new SourceActivity.EmployerRegistered(e.employerId());
  }
}
