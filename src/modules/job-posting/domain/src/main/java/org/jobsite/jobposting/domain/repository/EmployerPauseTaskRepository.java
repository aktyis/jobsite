package org.jobsite.jobposting.domain.repository;

import java.time.Instant;
import java.util.List;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;

/** Task rows of SAGA-DC-1 (not an aggregate). */
public interface EmployerPauseTaskRepository {

  /** INSERT ... ON CONFLICT DO NOTHING; true when a row was added. */
  boolean addIfAbsent(EmployerId employerId, JobPostingId jobPostingId, Instant createdAt);

  List<JobPostingId> findPending(int limit);

  /** FOR UPDATE SKIP LOCKED on the PENDING task of the posting; false when none can be locked. */
  boolean lockPending(JobPostingId jobPostingId);

  void markDone(JobPostingId jobPostingId, Instant doneAt);

  /** Counts one failed attempt and returns the new attempt count. */
  int recordFailure(JobPostingId jobPostingId);
}
