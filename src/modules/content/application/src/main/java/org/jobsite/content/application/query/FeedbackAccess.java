package org.jobsite.content.application.query;

import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.Role;
import org.jobsite.content.domain.model.ContentErrors;

/** INV-08: feedback results only for CONTENT_EDITOR or ADMIN with MFA. */
final class FeedbackAccess {

  private FeedbackAccess() {}

  /** {@code null} when allowed, else the error. */
  static Error check(Actor actor) {
    if (actor == null || !actor.hasAnyRole(Role.CONTENT_EDITOR, Role.ADMIN)) {
      return ContentErrors.forbidden();
    }
    if (!actor.mfaVerified()) {
      return ContentErrors.mfaRequired();
    }
    return null;
  }
}
