package org.jobsite.content.domain.policy;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.Role;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.content.domain.model.AudienceRole;
import org.jobsite.content.domain.model.ContentRef;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** Mutation audit T7: role resolution, ref length and the embed allow-list input. */
@Tag("BC-06")
class DomainBoundsTest {

  private static Actor user(Role... roles) {
    return Actor.user(
        new UserAccountId(UUID.fromString("00000000-0000-4000-a000-000000000001")),
        Set.of(roles),
        true);
  }

  @Test
  void rolesResolveToAudiences() {
    assertThat(AudienceRoleResolver.fromActor(user(Role.PARTNER))).contains(AudienceRole.PARTNER);
    assertThat(AudienceRoleResolver.fromActor(user(Role.JOB_SEEKER)))
        .contains(AudienceRole.JOB_SEEKER);
    assertThat(AudienceRoleResolver.fromActor(user(Role.EMPLOYER_RECRUITER)))
        .contains(AudienceRole.EMPLOYER);
    assertThat(AudienceRoleResolver.fromActor(user(Role.EMPLOYER_OWNER)))
        .contains(AudienceRole.EMPLOYER);
    assertThat(AudienceRoleResolver.fromActor(user(Role.ADMIN))).isEmpty();
    assertThat(AudienceRoleResolver.fromActor(Actor.guest())).isEmpty();
    assertThat(AudienceRoleResolver.fromActor(null)).isEmpty();
  }

  @Test
  void refsUpTo128CharactersAreValid() {
    assertThat(ContentRef.parse("x".repeat(128))).isPresent();
    assertThat(ContentRef.parse("x".repeat(129))).isEmpty();
    assertThat(ContentRef.parse(" ")).isEmpty();
    assertThat(ContentRef.parse(null)).isEmpty();
  }

  @Test
  void nullAndBlankConfiguredHostsAreIgnored() {
    Set<String> hosts = new HashSet<>(Arrays.asList(null, " ", "", "www.youtube.com"));
    EmbedHostPolicy policy = new EmbedHostPolicy(hosts);
    assertThat(policy.allows("https://www.youtube.com/embed/a")).isTrue();
    assertThat(policy.allows("https://other.example/embed/a")).isFalse();
  }
}
