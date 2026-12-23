package org.jobsite.buildingblocks.infrastructure.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.Role;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;

/** Review S5 / arch S3: least privilege without authentication, never MFA from foreign tokens. */
class SpringSecurityCurrentUserTest {

  private final SpringSecurityCurrentUser currentUser = new SpringSecurityCurrentUser();

  @AfterEach
  void clear() {
    SecurityContextHolder.clearContext();
  }

  @Test
  @DisplayName("no authentication on the thread: GUEST, not SYSTEM")
  void noAuthenticationIsGuest() {
    assertThat(currentUser.actor()).isEqualTo(Actor.guest());
  }

  @Test
  @DisplayName("a foreign token with ROLE_ADMIN maps to ADMIN without MFA")
  void foreignTokenWithoutMfa() {
    SecurityContextHolder.getContext()
        .setAuthentication(
            UsernamePasswordAuthenticationToken.authenticated(
                new UUID(0, 5).toString(), "", AuthorityUtils.createAuthorityList("ROLE_ADMIN")));

    Actor actor = currentUser.actor();

    assertThat(actor.roles()).containsExactly(Role.ADMIN);
    assertThat(actor.mfaVerified()).isFalse();
  }
}
