package org.jobsite.buildingblocks.infrastructure.security;

import java.util.Collection;
import java.util.Objects;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.Role;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

/**
 * An authenticated {@link Actor} (Foundations §8.2). Authorities are {@code ROLE_<name>}; an
 * administrative role is granted only when MFA is verified (§8.4), so a non-MFA admin fails every
 * {@code hasRole('ADMIN')} check and the problem mapping answers {@code COMMON_MFA_REQUIRED}.
 */
public final class ActorAuthentication extends AbstractAuthenticationToken {

  private static final long serialVersionUID = 1L;

  @SuppressWarnings(
      "serial") // records are not Serializable; tokens are never serialized (stateless)
  private final Actor actor;

  /** An authenticated token for the actor. */
  public ActorAuthentication(Actor actor) {
    super(authoritiesOf(Objects.requireNonNull(actor, "actor")));
    this.actor = actor;
    setAuthenticated(true);
  }

  /** The actor. */
  public Actor actor() {
    return actor;
  }

  @Override
  public Object getCredentials() {
    return "";
  }

  @Override
  public Object getPrincipal() {
    return actor.userAccountId() == null ? "" : actor.userAccountId().toString();
  }

  /** {@code ROLE_<name>} per role; administrative roles only with MFA. */
  static Collection<GrantedAuthority> authoritiesOf(Actor actor) {
    return actor.roles().stream()
        .filter(r -> !r.isAdministrative() || actor.mfaVerified())
        .map(Role::name)
        .sorted()
        .<GrantedAuthority>map(name -> new SimpleGrantedAuthority("ROLE_" + name))
        .toList();
  }

  @Override
  public boolean equals(Object o) {
    return o instanceof ActorAuthentication other && super.equals(o) && actor.equals(other.actor);
  }

  @Override
  public int hashCode() {
    return 31 * super.hashCode() + actor.hashCode();
  }
}
