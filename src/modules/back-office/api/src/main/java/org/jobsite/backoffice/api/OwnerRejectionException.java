package org.jobsite.backoffice.api;

import org.jobsite.backoffice.domain.model.AdminActionResult;
import org.jobsite.backoffice.domain.model.CompositeAdminActionResult;

/**
 * The owner module rejected the first step of a routed command: the answer is the owner's code and
 * the status of its kind, with the audit entry and the steps (the rejection is audited already).
 */
final class OwnerRejectionException extends RuntimeException {

  private static final long serialVersionUID = 1L;

  @SuppressWarnings("serial") // never serialized
  private final transient CompositeAdminActionResult result;

  OwnerRejectionException(CompositeAdminActionResult result) {
    super("owner rejected", null, false, false);
    this.result = result;
  }

  AdminActionResult<?> first() {
    return result.steps().get(0);
  }

  CompositeAdminActionResult result() {
    return result;
  }
}
