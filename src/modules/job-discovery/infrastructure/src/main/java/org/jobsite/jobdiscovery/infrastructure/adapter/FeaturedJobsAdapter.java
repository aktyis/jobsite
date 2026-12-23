package org.jobsite.jobdiscovery.infrastructure.adapter;

import java.util.List;
import java.util.Objects;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.content.contracts.api.ContentQueries;
import org.jobsite.jobdiscovery.domain.port.FeaturedJobsPort;
import org.springframework.beans.factory.ObjectProvider;

/** BC-06 {@link ContentQueries}: the editor's featured job ids. */
public final class FeaturedJobsAdapter implements FeaturedJobsPort {

  private final ObjectProvider<ContentQueries> upstream;

  public FeaturedJobsAdapter(ObjectProvider<ContentQueries> upstream) {
    this.upstream = Objects.requireNonNull(upstream, "upstream");
  }

  @Override
  public List<JobPostingId> featuredJobPostingIds() {
    return upstream.getObject().featuredJobPostingIds();
  }
}
