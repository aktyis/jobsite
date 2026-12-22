package org.jobsite.cvjobanalysis.application.subscriber;

import org.jobsite.buildingblocks.domain.Result;

/** Shared helpers of the BC-09 subscribers. */
final class Subscribers {

  static final String PREFIX = "cv-job-analysis.";

  private Subscribers() {}

  /** The outcome of a command without its value. */
  static Result<Void> outcome(Result<?> result) {
    return result.isSuccess() ? Result.success() : Result.failure(result.error());
  }
}
