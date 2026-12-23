package org.jobsite.applicationtracking.infrastructure.adapter;

import java.util.Objects;
import java.util.Optional;
import org.jobsite.applicationtracking.domain.port.EmployerNamePort;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.employer.contracts.api.EmployerPublicProfile;
import org.jobsite.employer.contracts.api.EmployerPublicProfileReader;
import org.springframework.beans.factory.ObjectProvider;

/**
 * BC-05 {@code EmployerPublicProfileReader} as the {@link EmployerNamePort}. The name is display
 * only, so any failure of the provider is an empty answer.
 */
public final class EmployerNamePortAdapter implements EmployerNamePort {

  private static final System.Logger LOG =
      System.getLogger(EmployerNamePortAdapter.class.getName());

  private final ObjectProvider<EmployerPublicProfileReader> upstream;

  public EmployerNamePortAdapter(ObjectProvider<EmployerPublicProfileReader> upstream) {
    this.upstream = Objects.requireNonNull(upstream, "upstream");
  }

  @Override
  public Optional<String> findName(EmployerId id) {
    try {
      return upstream.getObject().findPublicProfile(id).map(EmployerPublicProfile::name);
    } catch (RuntimeException e) {
      LOG.log(
          System.Logger.Level.WARNING,
          "employer name unavailable: employerId="
              + id.value()
              + " error="
              + e.getClass().getSimpleName());
      return Optional.empty();
    }
  }
}
