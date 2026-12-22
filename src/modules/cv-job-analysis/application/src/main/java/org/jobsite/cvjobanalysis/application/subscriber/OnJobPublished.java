package org.jobsite.cvjobanalysis.application.subscriber;

import java.util.Objects;
import org.jobsite.buildingblocks.application.IntegrationEventHandler;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.cvjobanalysis.application.command.AnalysisReason;
import org.jobsite.cvjobanalysis.application.command.AnalyzeJobPosting;
import org.jobsite.cvjobanalysis.application.command.AnalyzeJobPostingHandler;
import org.jobsite.jobposting.contracts.events.JobPublished;

/** #22 JobPublished: analyze the posting. */
public final class OnJobPublished implements IntegrationEventHandler<JobPublished> {

  public static final String NAME = Subscribers.PREFIX + "OnJobPublished";

  private final AnalyzeJobPostingHandler handler;

  public OnJobPublished(AnalyzeJobPostingHandler handler) {
    this.handler = Objects.requireNonNull(handler, "handler");
  }

  @Override
  public Class<JobPublished> eventType() {
    return JobPublished.class;
  }

  @Override
  public String name() {
    return NAME;
  }

  @Override
  public Result<Void> handle(EventEnvelope<JobPublished> envelope) {
    JobPublished e = envelope.payload();
    return Subscribers.outcome(
        handler.handle(new AnalyzeJobPosting(e.jobPostingId(), AnalysisReason.PUBLISHED)));
  }
}
