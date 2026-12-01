package org.jobsite.jobseekerprofile.contracts.api;

import java.util.Optional;
import org.jobsite.buildingblocks.contracts.Page;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/** Read API of BC-14 Back-Office over seeker accounts (package §9.3). */
public interface JobSeekerAdminReader {

  /** The account summary, or empty for an unknown seeker. */
  Optional<JobSeekerAccountSummary> findAccount(JobSeekerId jobSeekerId);

  /**
   * Seeker accounts, optionally filtered by status.
   *
   * @param accountStatus status name, or {@code null} for all
   * @param page zero-based page
   * @param size page size
   */
  Page<JobSeekerAccountSummary> search(String accountStatus, int page, int size);
}
