package org.jobsite.buildingblocks.infrastructure.security;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

/** questions.md §L P1-REV-SEC: the header stub cannot run next to another profile. */
class StubModeGuardTest {

  private static MockEnvironment profiles(String... active) {
    MockEnvironment env = new MockEnvironment();
    env.setActiveProfiles(active);
    return env;
  }

  @Test
  @DisplayName("prod,docker and no profile at all are refused")
  void refused() {
    assertThatThrownBy(() -> StubModeGuard.requireStubAllowed(profiles("prod", "docker")))
        .isInstanceOf(IllegalStateException.class);
    assertThatThrownBy(() -> StubModeGuard.requireStubAllowed(profiles()))
        .isInstanceOf(IllegalStateException.class);
  }

  @Test
  @DisplayName("local, docker, it and their combinations are allowed")
  void allowed() {
    assertThatCode(() -> StubModeGuard.requireStubAllowed(profiles("local", "it")))
        .doesNotThrowAnyException();
    assertThatCode(() -> StubModeGuard.requireStubAllowed(profiles("docker")))
        .doesNotThrowAnyException();
  }

  @Test
  @DisplayName("the default security mode is oidc (fail closed)")
  void defaultMode() {
    org.assertj.core.api.Assertions.assertThat(SecurityConfiguration.DEFAULT_MODE)
        .isEqualTo("oidc");
  }
}
