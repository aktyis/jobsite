package org.jobsite.activitytracking.application.subscriber;

import org.jobsite.activitytracking.application.command.TrackActivityService;
import org.jobsite.activitytracking.domain.model.SourceActivity;
import org.jobsite.matching.contracts.events.CandidateSearchPerformed;

/** Records {@code CandidateSearchPerformed} as an activity (package §5.4). */
public final class OnCandidateSearchPerformed extends TrackingSubscriber<CandidateSearchPerformed> {

  public OnCandidateSearchPerformed(TrackActivityService service) {
    super(CandidateSearchPerformed.class, "OnCandidateSearchPerformed", service);
  }

  @Override
  protected SourceActivity translate(CandidateSearchPerformed e) {
    return new SourceActivity.CandidateSearchPerformed(
        e.employerId(), e.jobPostingId(), e.skillCodes(), e.resultCount());
  }
}
