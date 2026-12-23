package org.jobsite.jobseekerprofile.contracts.api;

import java.util.Optional;
import org.jobsite.buildingblocks.contracts.Page;
import org.jobsite.buildingblocks.contracts.StaffOnly;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/** Read API of BC-14 Back-Office over seeker accounts (package §9.3). */
@StaffOnly
public interface JobSeekerAdminReader {

  /** The account summary, or empty for an unknown seeker. */
  Optional<JobSeekerAccountSummary> findAccount(JobSeekerId jobSeekerId);

  /**
   * Seeker accounts, optionally filtered by status.
   *
   * @param accountStatus status name, or {@code null} for all
   * @param page zero-based page, at least 0
   * @param size page size, 1 to 100 (Foundations §3.6)
   * @throws IllegalArgumentException if {@code page < 0} or {@code size} is outside 1 to 100 (a
   *     caller bug: BC-14 validates paging at its own REST boundary)
   */
  Page<JobSeekerAccountSummary> search(String accountStatus, int page, int size);
}
