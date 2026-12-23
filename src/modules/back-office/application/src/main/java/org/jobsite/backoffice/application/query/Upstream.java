package org.jobsite.backoffice.application.query;

import org.jobsite.backoffice.domain.model.BackOfficeErrors;
import org.jobsite.buildingblocks.domain.ErrorKind;
import org.jobsite.buildingblocks.domain.Result;

/**
 * Maps an owner read failure: an outage is BACK_OFFICE_UPSTREAM_UNAVAILABLE, others pass through.
 */
final class Upstream {

  private Upstream() {}

  static <T> Result<T> failure(Result<?> failed) {
    if (failed.error().kind() == ErrorKind.UNAVAILABLE) {
      return Result.failure(BackOfficeErrors.upstreamUnavailable());
    }
    return Result.failure(failed.error());
  }
}
