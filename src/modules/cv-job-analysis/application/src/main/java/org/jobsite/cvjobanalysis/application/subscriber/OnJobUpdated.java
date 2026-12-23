package org.jobsite.cvjobanalysis.application.subscriber;

import java.util.Objects;
import java.util.Set;
import org.jobsite.buildingblocks.application.IntegrationEventHandler;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.cvjobanalysis.application.command.AnalysisReason;
import org.jobsite.cvjobanalysis.application.command.AnalyzeJobPosting;
import org.jobsite.cvjobanalysis.application.command.AnalyzeJobPostingHandler;
import org.jobsite.jobposting.contracts.events.JobUpdated;

/**
 * #23 JobUpdated: re-analyze only when a field that the analysis reads has changed; any other
 * update is a successful no-op without a read of BC-07 (the names are BC-07's, C-3).
 */
public final class OnJobUpdated implements IntegrationEventHandler<JobUpdated> {

  public static final String NAME = Subscribers.PREFIX + "OnJobUpdated";

  static final Set<String> RELEVANT_FIELDS =
      Set.of(
          "title",
          "summary",
          "occupation",
          "requiredSkills",
          "educationLevel",
          "experienceRange",
          "workFormat",
          "location",
          "genderRequirement",
          "languageRequirements",
          "salaryRange");

  private final AnalyzeJobPostingHandler handler;

  public OnJobUpdated(AnalyzeJobPostingHandler handler) {
    this.handler = Objects.requireNonNull(handler, "handler");
  }

  @Override
  public Class<JobUpdated> eventType() {
    return JobUpdated.class;
  }

  @Override
  public String name() {
    return NAME;
  }

  @Override
  public Result<Void> handle(EventEnvelope<JobUpdated> envelope) {
    JobUpdated e = envelope.payload();
    if (e.changedFields().stream().noneMatch(RELEVANT_FIELDS::contains)) {
      return Result.success();
    }
    return Subscribers.outcome(
        handler.handle(new AnalyzeJobPosting(e.jobPostingId(), AnalysisReason.UPDATED)));
  }
}
