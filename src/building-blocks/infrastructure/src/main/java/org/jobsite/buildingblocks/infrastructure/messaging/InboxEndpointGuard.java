package org.jobsite.buildingblocks.infrastructure.messaging;

import java.util.Arrays;
import java.util.Set;
import org.springframework.boot.actuate.autoconfigure.web.server.ManagementPortType;
import org.springframework.core.env.Environment;

/**
 * questions.md §N Q-SAGA-02: the dead-letter tool ({@link InboxEndpoint}) runs in every profile,
 * but outside the developer profiles it must live on the management port only, never on the public
 * application port. Fail closed: the application refuses to start when the management server would
 * share the application port.
 *
 * <p>Developer profiles: at least one profile is active and <b>every</b> active profile is {@code
 * local}, {@code docker} or {@code it} (the same set as the stub security guard). There the
 * management server may share the application port (local tooling, the locked kernel tests and the
 * smoke gate call {@code /actuator/**} on the application port, and security runs in stub mode).
 */
public final class InboxEndpointGuard {

  /** Profiles in which the management server may share the application port. */
  public static final Set<String> DEVELOPER_PROFILES = Set.of("local", "docker", "it");

  private InboxEndpointGuard() {}

  /**
   * Throws {@link IllegalStateException} unless the active profiles are developer profiles or the
   * management server runs on its own port ({@code management.server.port} set and different from
   * {@code server.port}).
   */
  public static void requireManagementPort(Environment environment) {
    if (developerProfilesOnly(environment)) {
      return;
    }
    if (ManagementPortType.get(environment) != ManagementPortType.DIFFERENT) {
      throw new IllegalStateException(
          "the inbox dead-letter endpoint needs a separate management port outside the profiles "
              + DEVELOPER_PROFILES
              + ": set management.server.port to a port other than server.port (active profiles: "
              + Arrays.toString(environment.getActiveProfiles())
              + ")");
    }
  }

  static boolean developerProfilesOnly(Environment environment) {
    String[] active = environment.getActiveProfiles();
    return active.length > 0 && DEVELOPER_PROFILES.containsAll(Arrays.asList(active));
  }
}
