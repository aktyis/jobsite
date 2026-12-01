package org.jobsite.jobposting.contracts.api;

import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.AdminId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;

/** Moderation commands for BC-14 only (package §9.3). */
public interface JobPostingModerationApi {

  /** Suspends the posting; publishes {@code JobSuspended} #28. */
  Result<Void> suspend(JobPostingId id, AdminId adminId, String reason);

  /** Reinstates a suspended posting; publishes {@code JobPublished} #22. */
  Result<Void> reinstate(JobPostingId id, AdminId adminId);

  /** Removes a SUSPENDED posting (G-XQ-42); publishes {@code JobArchived} #27. */
  Result<Void> remove(JobPostingId id, AdminId adminId, String reason);
}
