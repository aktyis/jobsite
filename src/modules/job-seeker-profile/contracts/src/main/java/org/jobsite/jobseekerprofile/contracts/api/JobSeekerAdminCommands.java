package org.jobsite.jobseekerprofile.contracts.api;

import org.jobsite.buildingblocks.contracts.StaffOnly;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.AdminId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/**
 * Commands of BC-14 Back-Office to the owner (package §9.3). {@code AdminId.value} equals the
 * admin's {@code UserAccountId.value} (G-XQ-12). Login disable/enable is BC-14's separate call to
 * BC-01 (G-XQ-11).
 */
@StaffOnly
public interface JobSeekerAdminCommands {

  /**
   * Deactivates the seeker; publishes {@code JobSeekerDeactivated} #9 with {@code byAdmin=true}.
   */
  Result<Void> deactivate(JobSeekerId jobSeekerId, String reason, AdminId adminId);

  /**
   * Reactivates the seeker; publishes {@code JobSeekerReactivated} #48 with {@code byAdmin=true}.
   */
  Result<Void> reactivate(JobSeekerId jobSeekerId, AdminId adminId);
}
