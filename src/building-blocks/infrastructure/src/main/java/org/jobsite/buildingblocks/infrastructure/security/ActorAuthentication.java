package org.jobsite.buildingblocks.infrastructure.security;

import java.util.Collection;
import java.util.Objects;
import java.util.Optional;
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

  private final String sessionRef;

  /** An authenticated token for the actor, without session reference. */
  public ActorAuthentication(Actor actor) {
    this(actor, null);
  }

  /** An authenticated token for the actor with its session reference ({@code null} if none). */
  public ActorAuthentication(Actor actor, String sessionRef) {
    super(authoritiesOf(Objects.requireNonNull(actor, "actor")));
    this.actor = actor;
    this.sessionRef = sessionRef == null || sessionRef.isBlank() ? null : sessionRef;
    setAuthenticated(true);
  }

  /** The actor. */
  public Actor actor() {
    return actor;
  }

  /** The session reference (JWT {@code sid}/{@code jti}, stub {@code sid=}), if any. */
  public Optional<String> sessionRef() {
    return Optional.ofNullable(sessionRef);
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
    return o instanceof ActorAuthentication other
        && super.equals(o)
        && actor.equals(other.actor)
        && Objects.equals(sessionRef, other.sessionRef);
  }

  @Override
  public int hashCode() {
    return Objects.hash(super.hashCode(), actor, sessionRef);
  }
}
