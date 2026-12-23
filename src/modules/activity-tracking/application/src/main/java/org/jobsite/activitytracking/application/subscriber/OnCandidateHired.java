package org.jobsite.activitytracking.application.subscriber;

import org.jobsite.activitytracking.application.command.TrackActivityService;
import org.jobsite.activitytracking.domain.model.SourceActivity;
import org.jobsite.applicationtracking.contracts.events.CandidateHired;

/** Records {@code CandidateHired} as an activity (package §5.4). */
public final class OnCandidateHired extends TrackingSubscriber<CandidateHired> {

  public OnCandidateHired(TrackActivityService service) {
    super(CandidateHired.class, "OnCandidateHired", service);
  }

  @Override
  protected SourceActivity translate(CandidateHired e) {
    return new SourceActivity.CandidateHired(e.jobSeekerId(), e.jobPostingId());
  }
}
