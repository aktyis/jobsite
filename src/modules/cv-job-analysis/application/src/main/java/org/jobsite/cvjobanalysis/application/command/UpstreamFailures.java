package org.jobsite.cvjobanalysis.application.command;

import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.ErrorKind;
import org.jobsite.cvjobanalysis.domain.model.CvJobAnalysisErrors;

/** Maps a failure of an upstream port to BC-09's own code (INV: UNAVAILABLE is retried). */
final class UpstreamFailures {

  private UpstreamFailures() {}

  static Error map(Error error) {
    return error.kind() == ErrorKind.UNAVAILABLE
        ? CvJobAnalysisErrors.upstreamUnavailable()
        : error;
  }
}
