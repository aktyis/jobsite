package org.jobsite.matching.application.subscriber;

import java.util.Objects;
import org.jobsite.applicationtracking.contracts.events.CandidateHired;
import org.jobsite.buildingblocks.application.IntegrationEventHandler;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.matching.application.command.RecordHire;
import org.jobsite.matching.application.command.RecordHireHandler;

/** #42 CandidateHired. */
public final class OnCandidateHired implements IntegrationEventHandler<CandidateHired> {

  public static final String NAME = Subscribers.PREFIX + "OnCandidateHired";

  private final RecordHireHandler handler;

  public OnCandidateHired(RecordHireHandler handler) {
    this.handler = Objects.requireNonNull(handler, "handler");
  }

  @Override
  public Class<CandidateHired> eventType() {
    return CandidateHired.class;
  }

  @Override
  public String name() {
    return NAME;
  }

  @Override
  public Result<Void> handle(EventEnvelope<CandidateHired> envelope) {
    CandidateHired e = envelope.payload();
    return Subscribers.outcome(
        handler.handle(
            new RecordHire(e.applicationId(), e.jobSeekerId(), e.jobPostingId(), e.hiredAt())));
  }
}
