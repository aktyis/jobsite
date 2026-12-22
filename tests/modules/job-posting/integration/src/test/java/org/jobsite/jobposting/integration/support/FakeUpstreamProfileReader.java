package org.jobsite.jobposting.integration.support;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.employer.contracts.api.EmployerPublicProfile;
import org.jobsite.employer.contracts.api.EmployerPublicProfileReader;

/** Fake of the BC-05 {@link EmployerPublicProfileReader} contract. */
public final class FakeUpstreamProfileReader implements EmployerPublicProfileReader {

  private final Map<EmployerId, EmployerPublicProfile> profiles = new ConcurrentHashMap<>();

  public static EmployerPublicProfile profile(EmployerId id, String name) {
    return new EmployerPublicProfile(
        id,
        name,
        "About " + name,
        "en",
        "INFORMATION_TECHNOLOGY",
        "SIZE_11_50",
        "RAMALLAH",
        "AL_BIREH",
        "https://example.test",
        null,
        List.of(),
        true,
        "ACTIVE");
  }

  public void name(EmployerId id, String name) {
    profiles.put(id, profile(id, name));
  }

  @Override
  public Optional<EmployerPublicProfile> findPublicProfile(EmployerId employerId) {
    return Optional.ofNullable(profiles.get(employerId));
  }
}
