package org.jobsite.buildingblocks.infrastructure.messaging;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

/** questions.md §N Q-SAGA-02: the dead-letter tool lives on the management port outside dev. */
class InboxEndpointGuardTest {

  private static MockEnvironment env(String... profiles) {
    MockEnvironment environment = new MockEnvironment();
    environment.setActiveProfiles(profiles);
    return environment;
  }

  @Test
  @DisplayName("developer profiles may share the application port")
  void developerProfiles() {
    assertThatCode(() -> InboxEndpointGuard.requireManagementPort(env("local", "it")))
        .doesNotThrowAnyException();
    assertThatCode(() -> InboxEndpointGuard.requireManagementPort(env("docker")))
        .doesNotThrowAnyException();
  }

  @Test
  @DisplayName("no profile (prod) without a separate management port is refused")
  void prodWithoutManagementPort() {
    assertThatThrownBy(() -> InboxEndpointGuard.requireManagementPort(env()))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("management.server.port");
  }

  @Test
  @DisplayName("a non-developer profile mixed with docker is not a developer profile set")
  void mixedProfiles() {
    assertThatThrownBy(() -> InboxEndpointGuard.requireManagementPort(env("prod", "docker")))
        .isInstanceOf(IllegalStateException.class);
  }

  @Test
  @DisplayName("a management port equal to the server port is refused outside dev")
  void samePort() {
    MockEnvironment environment =
        env("prod")
            .withProperty("server.port", "8080")
            .withProperty("management.server.port", "8080");
    assertThatThrownBy(() -> InboxEndpointGuard.requireManagementPort(environment))
        .isInstanceOf(IllegalStateException.class);
    assertThatThrownBy(() ->
            InboxEndpointGuard.requireManagementPort(
                env().withProperty("management.server.port", "8080")))
        .isInstanceOf(IllegalStateException.class);
  }

  @Test
  @DisplayName("a separate management port is accepted in prod")
  void separatePort() {
    assertThatCode(() ->
            InboxEndpointGuard.requireManagementPort(
                env("prod").withProperty("management.server.port", "8081")))
        .doesNotThrowAnyException();
    assertThatCode(() ->
            InboxEndpointGuard.requireManagementPort(
                env()
                    .withProperty("server.port", "9000")
                    .withProperty("management.server.port", "9001")))
        .doesNotThrowAnyException();
  }

  @Test
  @DisplayName("control characters in logged selector values are replaced")
  void safeLogValues() {
    org.assertj.core.api.Assertions.assertThat(InboxEndpoint.safe("a\nb\rc")).isEqualTo("a_b_c");
    org.assertj.core.api.Assertions.assertThat(InboxEndpoint.safe(null)).isNull();
  }
}
