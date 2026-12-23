package org.jobsite.jobdiscovery.domain.port;

import java.util.Optional;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.jobdiscovery.domain.model.JobPostingSnapshot;

/** BC-07 read access, used by subscribers only. */
public interface JobPostingReaderPort {

  Optional<JobPostingSnapshot> findById(JobPostingId id);

  Optional<String> findSchemaOrgJsonLd(JobPostingId id);
}
