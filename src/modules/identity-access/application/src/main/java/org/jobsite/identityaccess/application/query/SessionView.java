package org.jobsite.identityaccess.application.query;

import java.time.Instant;
import java.util.Set;
import org.jobsite.buildingblocks.sharedkernel.Role;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;

/** A live session with the account's current roles and the idle warning time. */
public record SessionView(
    UserAccountId userAccountId, Set<Role> roles, Instant idleExpiresAt, Instant warnAt) {

  public SessionView {
    roles = roles == null ? Set.of() : Set.copyOf(roles);
  }
}
