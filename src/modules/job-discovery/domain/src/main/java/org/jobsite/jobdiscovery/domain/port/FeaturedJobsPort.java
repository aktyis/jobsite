package org.jobsite.jobdiscovery.domain.port;

import java.util.List;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;

/** BC-06 curated featured job ids (may contain unpublished jobs). */
public interface FeaturedJobsPort {

  List<JobPostingId> featuredJobPostingIds();
}
