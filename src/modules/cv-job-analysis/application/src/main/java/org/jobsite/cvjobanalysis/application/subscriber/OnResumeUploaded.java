package org.jobsite.cvjobanalysis.application.subscriber;

import java.util.Objects;
import org.jobsite.buildingblocks.application.IntegrationEventHandler;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.cvjobanalysis.application.command.ParseResume;
import org.jobsite.cvjobanalysis.application.command.ParseResumeHandler;
import org.jobsite.cvjobanalysis.domain.model.ResumeId;
import org.jobsite.jobseekerprofile.contracts.events.ResumeUploaded;

/** #3 ResumeUploaded: parse the new CV once. */
public final class OnResumeUploaded implements IntegrationEventHandler<ResumeUploaded> {

  public static final String NAME = Subscribers.PREFIX + "OnResumeUploaded";

  private final ParseResumeHandler handler;

  public OnResumeUploaded(ParseResumeHandler handler) {
    this.handler = Objects.requireNonNull(handler, "handler");
  }

  @Override
  public Class<ResumeUploaded> eventType() {
    return ResumeUploaded.class;
  }

  @Override
  public String name() {
    return NAME;
  }

  @Override
  public Result<Void> handle(EventEnvelope<ResumeUploaded> envelope) {
    ResumeUploaded e = envelope.payload();
    return Subscribers.outcome(
        handler.handle(
            new ParseResume(
                new ResumeId(e.resumeId()), e.jobSeekerId(), e.documentId(), e.fileType())));
  }
}
