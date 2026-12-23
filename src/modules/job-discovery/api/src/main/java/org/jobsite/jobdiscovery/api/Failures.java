package org.jobsite.jobdiscovery.api;

import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.infrastructure.ResultResponses;
import org.springframework.http.ResponseEntity;

/** Answers a failure found in the web layer (bad input) as problem+json. */
final class Failures {

  private Failures() {}

  static ResponseEntity<?> of(Error error) {
    return ResultResponses.ok(Result.<Object>failure(error), o -> o);
  }
}
