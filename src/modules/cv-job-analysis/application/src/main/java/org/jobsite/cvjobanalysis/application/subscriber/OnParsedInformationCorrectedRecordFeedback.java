package org.jobsite.cvjobanalysis.application.subscriber;

import java.util.Objects;
import org.jobsite.buildingblocks.application.IntegrationEventHandler;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.cvjobanalysis.application.command.RecordParseDecisions;
import org.jobsite.cvjobanalysis.application.command.RecordParseDecisionsHandler;
import org.jobsite.cvjobanalysis.domain.model.ResumeId;
import org.jobsite.jobseekerprofile.contracts.events.ParsedInformationCorrected;

/** #5 ParsedInformationCorrected: record the parser feedback. */
public final class OnParsedInformationCorrectedRecordFeedback
    implements IntegrationEventHandler<ParsedInformationCorrected> {

  public static final String NAME =
      Subscribers.PREFIX + "OnParsedInformationCorrectedRecordFeedback";

  private final RecordParseDecisionsHandler handler;

  public OnParsedInformationCorrectedRecordFeedback(RecordParseDecisionsHandler handler) {
    this.handler = Objects.requireNonNull(handler, "handler");
  }

  @Override
  public Class<ParsedInformationCorrected> eventType() {
    return ParsedInformationCorrected.class;
  }

  @Override
  public String name() {
    return NAME;
  }

  @Override
  public Result<Void> handle(EventEnvelope<ParsedInformationCorrected> envelope) {
    ParsedInformationCorrected e = envelope.payload();
    return Subscribers.outcome(
        handler.handle(new RecordParseDecisions(e.jobSeekerId(), new ResumeId(e.resumeId()))));
  }
}
