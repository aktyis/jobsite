package org.jobsite.notification.domain.port;

import java.util.Optional;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.notification.domain.model.JobInfo;

/** Title and owner of a job posting from BC-07. */
public interface JobInfoPort {

  Result<Optional<JobInfo>> find(JobPostingId id);
}
