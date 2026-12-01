package org.jobsite.buildingblocks.infrastructure.security;

import java.util.Arrays;
import java.util.Set;
import org.springframework.core.env.Environment;

/**
 * questions.md §L P1-REV-SEC (Foundations §8.2): the header stub runs only when at least one
 * profile is active and <b>every</b> active profile is {@code local}, {@code docker} or {@code it}.
 * {@code prod,docker} or no profile at all is refused at startup.
 */
final class StubModeGuard {

  static final Set<String> ALLOWED_PROFILES = Set.of("local", "docker", "it");

  private StubModeGuard() {}

  static void requireStubAllowed(Environment environment) {
    String[] active = environment.getActiveProfiles();
    if (active.length == 0 || !ALLOWED_PROFILES.containsAll(Arrays.asList(active))) {
      throw new IllegalStateException(
          SecurityConfiguration.MODE_PROPERTY
              + "=stub is allowed only when every active profile is one of "
              + ALLOWED_PROFILES
              + "; active profiles: "
              + Arrays.toString(active));
    }
  }
}
