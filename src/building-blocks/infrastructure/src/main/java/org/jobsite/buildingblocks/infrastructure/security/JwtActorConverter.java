package org.jobsite.buildingblocks.infrastructure.security;

import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.Role;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.springframework.core.convert.converter.Converter;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;

/**
 * OIDC mode (Foundations §8.2): {@code sub} = {@code UserAccountId}; roles from {@code
 * realm_access.roles} (names of §3.7, other entries ignored); {@code mfaVerified} = the {@code amr}
 * claim contains {@code mfa} or {@code otp}.
 */
final class JwtActorConverter implements Converter<Jwt, AbstractAuthenticationToken> {

  @Override
  public AbstractAuthenticationToken convert(Jwt jwt) {
    UUID subject;
    try {
      subject = UUID.fromString(jwt.getSubject());
    } catch (IllegalArgumentException | NullPointerException e) {
      throw new InvalidBearerTokenException("the token subject is not a user account id");
    }
    String session = jwt.getClaimAsString("sid");
    return new ActorAuthentication(
        Actor.user(new UserAccountId(subject), roles(jwt), mfaVerified(jwt)),
        session != null ? session : jwt.getId());
  }

  static Set<Role> roles(Jwt jwt) {
    Set<Role> roles = EnumSet.noneOf(Role.class);
    if (jwt.getClaim("realm_access") instanceof Map<?, ?> realm
        && realm.get("roles") instanceof Collection<?> names) {
      for (Object name : names) {
        for (Role role : Role.values()) {
          if (role.name().equals(String.valueOf(name))) {
            roles.add(role);
          }
        }
      }
    }
    return roles;
  }

  static boolean mfaVerified(Jwt jwt) {
    List<String> amr = jwt.getClaimAsStringList("amr");
    return amr != null && (amr.contains("mfa") || amr.contains("otp"));
  }
}
