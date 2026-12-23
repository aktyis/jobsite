package org.jobsite.jobdiscovery.application.subscriber;

import java.time.Instant;
import java.util.Objects;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.jobdiscovery.domain.model.JobDiscoveryErrors;
import org.jobsite.jobdiscovery.domain.port.JobListingIndex;

/** #24-#28: status and deadline changes hit the index at once; an unknown listing is a no-op. */
public final class JobStatusChangeHandler {

  private final JobListingIndex listings;

  public JobStatusChangeHandler(JobListingIndex listings) {
    this.listings = Objects.requireNonNull(listings, "listings");
  }

  /** Sets the status; Success also when the listing is unknown. */
  public Result<Void> changeStatus(JobPostingId id, String status, Instant eventAt) {
    try {
      listings.markStatus(id, status, eventAt);
      return Result.success();
    } catch (RuntimeException e) {
      return Result.failure(JobDiscoveryErrors.indexUnavailable());
    }
  }

  /** Sets the deadline; Success also when the listing is unknown. */
  public Result<Void> extendDeadline(
      JobPostingId id, java.time.LocalDate deadline, Instant eventAt) {
    try {
      listings.updateDeadline(id, deadline, eventAt);
      return Result.success();
    } catch (RuntimeException e) {
      return Result.failure(JobDiscoveryErrors.indexUnavailable());
    }
  }
}
