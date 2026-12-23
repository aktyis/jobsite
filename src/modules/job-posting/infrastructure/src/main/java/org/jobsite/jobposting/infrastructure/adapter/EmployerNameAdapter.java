package org.jobsite.jobposting.infrastructure.adapter;

import java.util.Objects;
import java.util.Optional;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.employer.contracts.api.EmployerPublicProfile;
import org.jobsite.employer.contracts.api.EmployerPublicProfileReader;
import org.jobsite.jobposting.domain.port.EmployerNamePort;

/** The company name of the BC-05 public profile as the {@link EmployerNamePort}. */
public final class EmployerNameAdapter implements EmployerNamePort {

  private final EmployerPublicProfileReader reader;

  public EmployerNameAdapter(EmployerPublicProfileReader reader) {
    this.reader = Objects.requireNonNull(reader, "reader");
  }

  @Override
  public Optional<String> findCompanyName(EmployerId id) {
    return reader.findPublicProfile(id).map(EmployerPublicProfile::name);
  }
}
