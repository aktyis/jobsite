package org.jobsite.cvjobanalysis.application.command;

import java.util.Objects;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.cvjobanalysis.domain.model.CvJobAnalysisErrors;
import org.jobsite.cvjobanalysis.domain.policy.ConfidencePolicy;

/** #39: stores a new low-confidence threshold; an invalid value is rejected and never logged. */
public final class UpdateConfidenceThresholdHandler
    implements CommandHandler<UpdateConfidenceThreshold, Void> {

  public static final String SETTING_KEY = "cv-job-analysis.low-confidence-threshold";

  private static final System.Logger LOG =
      System.getLogger(UpdateConfidenceThresholdHandler.class.getName());

  private final CommandDependencies d;

  public UpdateConfidenceThresholdHandler(CommandDependencies deps) {
    this.d = Objects.requireNonNull(deps, "deps");
  }

  @Override
  public Class<UpdateConfidenceThreshold> commandType() {
    return UpdateConfidenceThreshold.class;
  }

  @Override
  public Result<Void> handle(UpdateConfidenceThreshold c) {
    Result<ConfidencePolicy> policy = parse(c.rawValue());
    if (policy.isFailure()) {
      LOG.log(
          System.Logger.Level.WARNING,
          "setting " + SETTING_KEY + " ignored: the value is not an integer from 0 to 100");
      return Result.failure(policy.error());
    }
    d.settings().saveConfidenceThreshold(policy.value().lowConfidenceThreshold(), c.changedAt());
    return Result.success();
  }

  private static Result<ConfidencePolicy> parse(String raw) {
    if (raw == null || !raw.strip().matches("[+-]?\\d{1,9}")) {
      return Result.failure(CvJobAnalysisErrors.invalidThreshold());
    }
    return ConfidencePolicy.of(Integer.parseInt(raw.strip()));
  }
}
