package org.jobsite.activitytracking.application.subscriber;

import org.jobsite.activitytracking.application.command.TrackActivityService;
import org.jobsite.activitytracking.domain.model.SourceActivity;
import org.jobsite.matching.contracts.events.CandidateAddedToTalentPool;

/** Records {@code CandidateAddedToTalentPool} as an activity (package §5.4). */
public final class OnCandidateAddedToTalentPool
    extends TrackingSubscriber<CandidateAddedToTalentPool> {

  public OnCandidateAddedToTalentPool(TrackActivityService service) {
    super(CandidateAddedToTalentPool.class, "OnCandidateAddedToTalentPool", service);
  }

  @Override
  protected SourceActivity translate(CandidateAddedToTalentPool e) {
    return new SourceActivity.CandidateAddedToTalentPool(e.employerId(), e.jobSeekerId());
  }
}
