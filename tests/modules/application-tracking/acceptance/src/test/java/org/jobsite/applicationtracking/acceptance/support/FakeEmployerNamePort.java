package org.jobsite.applicationtracking.acceptance.support;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import org.jobsite.applicationtracking.domain.port.EmployerNamePort;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;

/** Port fake for BC-05 display names (best effort: unknown employers have none). */
public final class FakeEmployerNamePort implements EmployerNamePort {

  private final Map<EmployerId, String> names = new HashMap<>();

  public void put(EmployerId employer, String name) {
    names.put(employer, name);
  }

  @Override
  public Optional<String> findName(EmployerId id) {
    return Optional.ofNullable(names.get(id));
  }
}
