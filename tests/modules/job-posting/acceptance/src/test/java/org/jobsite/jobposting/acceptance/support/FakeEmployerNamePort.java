package org.jobsite.jobposting.acceptance.support;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.jobposting.domain.port.EmployerNamePort;

/** Fake {@link EmployerNamePort}: company names for the JSON-LD {@code hiringOrganization}. */
public final class FakeEmployerNamePort implements EmployerNamePort {

  private final Map<EmployerId, String> names = new HashMap<>();

  @Override
  public synchronized Optional<String> findCompanyName(EmployerId id) {
    return Optional.ofNullable(names.get(id));
  }

  public synchronized void name(EmployerId id, String name) {
    names.put(id, name);
  }
}
