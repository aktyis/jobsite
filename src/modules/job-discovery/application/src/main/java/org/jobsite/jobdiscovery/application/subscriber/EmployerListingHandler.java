package org.jobsite.jobdiscovery.application.subscriber;

import java.net.URI;
import java.time.Instant;
import java.util.Objects;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.jobdiscovery.domain.model.EmployerListingInfo;
import org.jobsite.jobdiscovery.domain.model.JobDiscoveryErrors;
import org.jobsite.jobdiscovery.domain.port.EmployerPublicProfilePort;
import org.jobsite.jobdiscovery.domain.port.JobListingIndex;

/** #21a, #21c, #50: employer changes reach every listing of the employer (INV-BC12-02). */
public final class EmployerListingHandler {

  private final JobListingIndex listings;
  private final EmployerPublicProfilePort employers;
  private final ListingProjector projector;

  public EmployerListingHandler(
      JobListingIndex listings, EmployerPublicProfilePort employers, ListingProjector projector) {
    this.listings = Objects.requireNonNull(listings, "listings");
    this.employers = Objects.requireNonNull(employers, "employers");
    this.projector = Objects.requireNonNull(projector, "projector");
  }

  /** Sets or removes the badge on all listings of the employer. */
  public Result<Void> setBadge(EmployerId employer, boolean badge, Instant eventAt) {
    try {
      listings.setBadgeByEmployer(employer, badge, eventAt);
      return Result.success();
    } catch (RuntimeException e) {
      return Result.failure(JobDiscoveryErrors.indexUnavailable());
    }
  }

  /** Takes name, logo, sector and badge from BC-05 (current truth). */
  public Result<Void> refresh(EmployerId employer, Instant eventAt) {
    try {
      EmployerListingInfo info = employers.findById(employer).orElse(null);
      if (info == null) {
        return Result.success();
      }
      URI logo = projector.logoOf(info);
      listings.updateByEmployer(employer, info, logo, eventAt);
      return Result.success();
    } catch (RuntimeException e) {
      return Result.failure(JobDiscoveryErrors.indexUnavailable());
    }
  }
}
