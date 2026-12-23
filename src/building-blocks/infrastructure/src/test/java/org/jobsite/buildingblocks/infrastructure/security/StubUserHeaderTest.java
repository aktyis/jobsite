package org.jobsite.buildingblocks.infrastructure.security;

import static org.assertj.core.api.Assertions.assertThat;

import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.Role;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Stub header (Foundations §8.2) and authority mapping (§8.4). */
class StubUserHeaderTest {

  private static final String ID = "3f2b8c1e-5d4a-4e7b-9c0d-1a2b3c4d5e6f";

  @Test
  @DisplayName("id, roles and mfa are parsed; mfa defaults to false")
  void parses() {
    Actor actor =
        StubUserHeader.parse(ID + ";roles=JOB_SEEKER, employer_owner;mfa=true").orElseThrow();
    assertThat(actor.userAccountId().toString()).isEqualTo(ID);
    assertThat(actor.roles()).containsExactlyInAnyOrder(Role.JOB_SEEKER, Role.EMPLOYER_OWNER);
    assertThat(actor.mfaVerified()).isTrue();
    assertThat(StubUserHeader.parse(ID).orElseThrow().mfaVerified()).isFalse();
    assertThat(StubUserHeader.parse(ID + ";roles=").orElseThrow().roles()).isEmpty();
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "",
        "not-a-uuid",
        ID + ";roles=KING",
        ID + ";mfa=yes",
        ID + ";color=red",
        ID + ";x"
      })
  @DisplayName("malformed headers are rejected")
  void rejects(String header) {
    assertThat(StubUserHeader.parse(header)).isEmpty();
  }

  @Test
  @DisplayName("administrative authorities only with MFA")
  void authorities() {
    Actor noMfa = StubUserHeader.parse(ID + ";roles=ADMIN,JOB_SEEKER").orElseThrow();
    Actor mfa = StubUserHeader.parse(ID + ";roles=ADMIN;mfa=true").orElseThrow();
    assertThat(new ActorAuthentication(noMfa).getAuthorities())
        .extracting(Object::toString)
        .containsExactly("ROLE_JOB_SEEKER");
    assertThat(new ActorAuthentication(mfa).getAuthorities())
        .extracting(Object::toString)
        .containsExactly("ROLE_ADMIN");
  }
}
