package org.jobsite.buildingblocks.infrastructure.security;

import java.util.EnumSet;
import java.util.Set;
import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.CurrentUser;
import org.jobsite.buildingblocks.sharedkernel.Role;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * The only {@link CurrentUser} (Foundations §5.8, §8.2; R25), over the Spring Security context: an
 * {@link ActorAuthentication} yields its actor, an anonymous request yields {@link Actor#guest()},
 * and no authentication at all (event handlers, scheduled jobs, direct bus calls outside a request)
 * yields {@link Actor#system()}. Other authenticated tokens (e.g. Spring Security test support) are
 * mapped from their {@code ROLE_*} authorities; their name must be a user account id.
 */
public final class SpringSecurityCurrentUser implements CurrentUser {

  @Override
  public Actor actor() {
    Authentication auth = SecurityContextHolder.getContext().getAuthentication();
    if (auth == null) {
      return Actor.system();
    }
    if (auth instanceof ActorAuthentication actorAuthentication) {
      return actorAuthentication.actor();
    }
    if (auth instanceof AnonymousAuthenticationToken || !auth.isAuthenticated()) {
      return Actor.guest();
    }
    UUID account;
    try {
      account = UUID.fromString(auth.getName());
    } catch (IllegalArgumentException e) {
      throw new IllegalStateException(
          "authenticated principal '" + auth.getName() + "' is not a user account id", e);
    }
    Set<Role> roles = EnumSet.noneOf(Role.class);
    for (GrantedAuthority authority : auth.getAuthorities()) {
      String name = authority.getAuthority();
      for (Role role : Role.values()) {
        if (("ROLE_" + role.name()).equals(name)) {
          roles.add(role);
        }
      }
    }
    return Actor.user(
        new UserAccountId(account), roles, roles.stream().anyMatch(Role::isAdministrative));
  }
}
