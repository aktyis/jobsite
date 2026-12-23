package org.jobsite.buildingblocks.sharedkernel;

import java.util.Arrays;
import java.util.Objects;
import java.util.Set;

/**
 * Who performs a command or query (Foundations §5.2, §8.2; K-45). Controllers take it from {@link
 * CurrentUser#actor()} and put it into the command/query record; event handlers and scheduled jobs
 * use {@link #system()}.
 *
 * @param userAccountId the account; required for {@link ActorType#USER}, {@code null} for {@link
 *     ActorType#GUEST} and {@link ActorType#SYSTEM}
 * @param roles the roles (unmodifiable; {@code null} means none)
 * @param mfaVerified whether the session passed MFA (§8.4)
 * @param type the kind of caller
 */
public record Actor(
    UserAccountId userAccountId, Set<Role> roles, boolean mfaVerified, ActorType type) {

  private static final Actor GUEST = new Actor(null, Set.of(Role.GUEST), false, ActorType.GUEST);
  private static final Actor SYSTEM = new Actor(null, Set.of(), false, ActorType.SYSTEM);

  /** Copies the roles and checks that only USER actors carry a user account. */
  public Actor {
    Objects.requireNonNull(type, "type");
    roles = roles == null ? Set.of() : Set.copyOf(roles);
    if (type == ActorType.USER && userAccountId == null) {
      throw new IllegalArgumentException("a USER actor needs a userAccountId");
    }
    if (type != ActorType.USER && userAccountId != null) {
      throw new IllegalArgumentException("a " + type + " actor has no userAccountId");
    }
  }

  /** An authenticated user with the given roles. */
  public static Actor user(UserAccountId userAccountId, Set<Role> roles, boolean mfaVerified) {
    return new Actor(
        Objects.requireNonNull(userAccountId, "userAccountId"), roles, mfaVerified, ActorType.USER);
  }

  /** The unauthenticated caller: roles {GUEST}, no user id, no MFA. */
  public static Actor guest() {
    return GUEST;
  }

  /** The system (event handlers, scheduled jobs): no roles, no user id. */
  public static Actor system() {
    return SYSTEM;
  }

  /** Whether the actor holds the role. */
  public boolean hasRole(Role role) {
    return roles.contains(role);
  }

  /** Whether the actor holds at least one of the roles ({@code false} for none given). */
  public boolean hasAnyRole(Role... roles) {
    return Arrays.stream(roles).anyMatch(this.roles::contains);
  }

  /** Whether the actor holds at least one administrative role (§8.4). */
  public boolean isAdministrative() {
    return roles.stream().anyMatch(Role::isAdministrative);
  }
}
