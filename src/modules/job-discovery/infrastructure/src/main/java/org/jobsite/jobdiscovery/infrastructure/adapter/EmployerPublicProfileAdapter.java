package org.jobsite.jobdiscovery.infrastructure.adapter;

import java.util.Objects;
import java.util.Optional;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.employer.contracts.api.EmployerPublicProfile;
import org.jobsite.employer.contracts.api.EmployerPublicProfileReader;
import org.jobsite.jobdiscovery.domain.model.EmployerListingInfo;
import org.jobsite.jobdiscovery.domain.port.EmployerPublicProfilePort;
import org.springframework.beans.factory.ObjectProvider;

/** BC-05 {@link EmployerPublicProfileReader} as the employer source of the listing. */
public final class EmployerPublicProfileAdapter implements EmployerPublicProfilePort {

  private final ObjectProvider<EmployerPublicProfileReader> upstream;

  public EmployerPublicProfileAdapter(ObjectProvider<EmployerPublicProfileReader> upstream) {
    this.upstream = Objects.requireNonNull(upstream, "upstream");
  }

  @Override
  public Optional<EmployerListingInfo> findById(EmployerId id) {
    return upstream.getObject().findPublicProfile(id).map(EmployerPublicProfileAdapter::info);
  }

  private static EmployerListingInfo info(EmployerPublicProfile p) {
    return new EmployerListingInfo(
        p.employerId(), p.name(), p.logoDocumentId(), p.industryCode(), p.verifiedBadge());
  }
}
