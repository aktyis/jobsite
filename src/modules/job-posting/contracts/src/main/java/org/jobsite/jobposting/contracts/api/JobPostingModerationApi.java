package org.jobsite.jobposting.contracts.api;

import org.jobsite.buildingblocks.contracts.StaffOnly;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.AdminId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.jobposting.contracts.events.JobSuspensionReason;

/** Moderation commands for BC-14 only (package §9.3). */
@StaffOnly
public interface JobPostingModerationApi {

  /**
   * Suspends the posting; publishes {@code JobSuspended} #28 with {@code reasonCode} only.
   *
   * @param id the posting
   * @param adminId the moderating administrator
   * @param reasonCode mandatory closed reason code (§Q P3-BC07-P01)
   * @param note optional moderator note (nullable); stays inside BC-07 (status history), never
   *     enters an event payload and is never logged
   */
  Result<Void> suspend(
      JobPostingId id, AdminId adminId, JobSuspensionReason reasonCode, String note);

  /** Reinstates a suspended posting; publishes {@code JobPublished} #22. */
  Result<Void> reinstate(JobPostingId id, AdminId adminId);

  /** Removes a SUSPENDED posting (G-XQ-42); publishes {@code JobArchived} #27. */
  Result<Void> remove(JobPostingId id, AdminId adminId, String reason);
}
