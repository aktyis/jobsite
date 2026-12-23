package org.jobsite.jobdiscovery.application.testkit;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.jobdiscovery.domain.model.EmployerListingInfo;
import org.jobsite.jobdiscovery.domain.port.EmployerPublicProfilePort;

/** BC-05 reader fake: the current public profile of each employer. */
public final class FakeEmployerPublicProfilePort implements EmployerPublicProfilePort {

  private final Map<EmployerId, EmployerListingInfo> profiles = new HashMap<>();
  private boolean down;

  public void put(EmployerListingInfo info) {
    profiles.put(info.employerId(), info);
  }

  public void down(boolean value) {
    down = value;
  }

  @Override
  public Optional<EmployerListingInfo> findById(EmployerId id) {
    if (down) {
      throw new IllegalStateException("BC-05 is down (test)");
    }
    return Optional.ofNullable(profiles.get(id));
  }
}
