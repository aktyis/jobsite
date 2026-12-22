package org.jobsite.cvjobanalysis.application.command;

import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.cvjobanalysis.domain.model.CvJobAnalysisErrors;
import org.jobsite.cvjobanalysis.domain.model.ExtractedFieldId;
import org.jobsite.cvjobanalysis.domain.model.ParsedResume;
import org.jobsite.cvjobanalysis.domain.model.ReviewDecision;
import org.jobsite.cvjobanalysis.domain.port.ParseDecision;

/** #5: stores the seeker's decisions next to the unchanged parse result (FR-84). */
public final class RecordParseDecisionsHandler
    implements CommandHandler<RecordParseDecisions, Integer> {

  private static final System.Logger LOG =
      System.getLogger(RecordParseDecisionsHandler.class.getName());

  private final CommandDependencies d;
  private final PurgeGuard guard;

  public RecordParseDecisionsHandler(CommandDependencies deps, PurgeGuard guard) {
    this.d = Objects.requireNonNull(deps, "deps");
    this.guard = Objects.requireNonNull(guard, "guard");
  }

  @Override
  public Class<RecordParseDecisions> commandType() {
    return RecordParseDecisions.class;
  }

  @Override
  public Result<Integer> handle(RecordParseDecisions c) {
    if (guard.blocks(c.jobSeekerId(), "RecordParseDecisions")) {
      return Result.success(0);
    }
    Result<List<ParseDecision>> read =
        d.seekerProfiles().findParseDecisions(c.jobSeekerId(), c.resumeId());
    if (read.isFailure()) {
      return Result.failure(UpstreamFailures.map(read.error()));
    }
    List<ParseDecision> decisions = read.value();
    if (decisions.isEmpty()) {
      LOG.log(
          System.Logger.Level.INFO,
          "stale parse decision event, nothing recorded: jobSeekerId="
              + c.jobSeekerId().value()
              + " resumeId="
              + c.resumeId().value());
      return Result.success(0);
    }
    ParsedResume p = d.parsedResumes().findByResumeId(c.resumeId()).orElse(null);
    if (p == null) {
      return Result.failure(CvJobAnalysisErrors.parsedResumeNotFound());
    }
    int recorded = 0;
    for (ParseDecision decision : decisions) {
      ReviewDecision mapped = map(decision);
      if (mapped == null) {
        LOG.log(
            System.Logger.Level.WARNING,
            "parse decision skipped (not understood): fieldId=" + decision.fieldId());
        continue;
      }
      Result<Void> r =
          p.recordDecision(new ExtractedFieldId(decision.fieldId()), mapped, d.clock().instant());
      if (r.isFailure()) {
        if (r.error().code().equals(CvJobAnalysisErrors.FIELD_NOT_FOUND)) {
          LOG.log(
              System.Logger.Level.WARNING,
              "parse decision skipped (unknown field): fieldId=" + decision.fieldId());
          continue;
        }
        return Result.failure(r.error());
      }
      recorded++;
    }
    d.parsedResumes().save(p);
    p.pullDomainEvents();
    return Result.success(recorded);
  }

  private static ReviewDecision map(ParseDecision decision) {
    UUID id = decision.fieldId();
    if (id == null || decision.decision() == null) {
      return null;
    }
    return switch (decision.decision()) {
      case "ACCEPTED" -> new ReviewDecision.Accepted();
      case "REJECTED" -> new ReviewDecision.Rejected();
      case "CORRECTED" ->
          decision.correctedValue() == null
              ? null
              : new ReviewDecision.Corrected(decision.correctedValue());
      default -> null;
    };
  }
}
