package org.jobsite.jobdiscovery.integration.support;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.employer.contracts.api.EmployerPublicProfile;
import org.jobsite.employer.contracts.api.EmployerPublicProfileReader;

/** Fake of the BC-05 {@link EmployerPublicProfileReader}. */
public final class FakeUpstreamEmployerPublicProfileReader implements EmployerPublicProfileReader {

  private final Map<EmployerId, EmployerPublicProfile> profiles = new ConcurrentHashMap<>();

  public void put(
      EmployerId id, String name, DocumentId logo, String industryCode, boolean verifiedBadge) {
    profiles.put(
        id,
        new EmployerPublicProfile(
            id,
            name,
            null,
            null,
            industryCode,
            null,
            "PS-RBH",
            null,
            null,
            logo,
            List.of(),
            verifiedBadge,
            "ACTIVE"));
  }

  public void reset() {
    profiles.clear();
  }

  @Override
  public Optional<EmployerPublicProfile> findPublicProfile(EmployerId employerId) {
    return Optional.ofNullable(profiles.get(employerId));
  }
}
