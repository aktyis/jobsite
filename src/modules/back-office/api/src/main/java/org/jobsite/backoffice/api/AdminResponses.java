package org.jobsite.backoffice.api;

import org.jobsite.backoffice.api.dto.AdminActionResponse;
import org.jobsite.backoffice.domain.model.ActionOutcome;
import org.jobsite.backoffice.domain.model.CompositeAdminActionResult;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.infrastructure.web.ResultFailureException;
import org.springframework.http.ResponseEntity;

/** Answers of routed commands. */
final class AdminResponses {

  private AdminResponses() {}

  /** 200 with the steps; a rejected first step is the owner's problem (it is audited already). */
  static ResponseEntity<AdminActionResponse> action(Result<CompositeAdminActionResult> result) {
    CompositeAdminActionResult composite = checked(result);
    return ResponseEntity.ok(Dtos.action(composite));
  }

  static CompositeAdminActionResult checked(Result<CompositeAdminActionResult> result) {
    if (result.isFailure()) {
      throw new ResultFailureException(result.error());
    }
    CompositeAdminActionResult composite = result.value();
    if (!composite.steps().isEmpty()
        && composite.steps().get(0).outcome() == ActionOutcome.REJECTED) {
      throw new OwnerRejectionException(composite);
    }
    return composite;
  }
}
