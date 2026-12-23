package org.jobsite.applicationtracking.integration.support;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.employer.contracts.api.EmployerPublicProfile;
import org.jobsite.employer.contracts.api.EmployerPublicProfileReader;

/** Fake of the BC-05 {@link EmployerPublicProfileReader} contract; static state. */
public final class FakeUpstreamEmployerProfileReader implements EmployerPublicProfileReader {

  private static final Map<EmployerId, EmployerPublicProfile> PROFILES = new ConcurrentHashMap<>();

  public static void reset() {
    PROFILES.clear();
  }

  public void put(EmployerId employer, String name) {
    PROFILES.put(
        employer,
        new EmployerPublicProfile(
            employer, name, null, null, null, null, null, null, null, null, List.of(), false,
            "ACTIVE"));
  }

  @Override
  public Optional<EmployerPublicProfile> findPublicProfile(EmployerId employerId) {
    return Optional.ofNullable(PROFILES.get(employerId));
  }
}
