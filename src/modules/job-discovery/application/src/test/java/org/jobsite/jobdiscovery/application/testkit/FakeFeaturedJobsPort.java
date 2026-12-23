package org.jobsite.jobdiscovery.application.testkit;

import java.util.List;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.jobdiscovery.domain.port.FeaturedJobsPort;

/** BC-06 fake: the curated ids in the editor's order; can fail. */
public final class FakeFeaturedJobsPort implements FeaturedJobsPort {

  private List<JobPostingId> ids = List.of();
  private boolean down;

  public void featured(JobPostingId... jobs) {
    ids = List.of(jobs);
  }

  public void down(boolean value) {
    down = value;
  }

  @Override
  public List<JobPostingId> featuredJobPostingIds() {
    if (down) {
      throw new IllegalStateException("BC-06 is down (test)");
    }
    return ids;
  }
}
