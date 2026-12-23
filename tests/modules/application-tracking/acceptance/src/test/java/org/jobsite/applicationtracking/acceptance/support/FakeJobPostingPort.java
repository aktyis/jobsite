package org.jobsite.applicationtracking.acceptance.support;

import java.util.HashMap;
import java.util.Map;
import org.jobsite.applicationtracking.domain.model.JobSnapshot;
import org.jobsite.applicationtracking.domain.port.JobPostingPort;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;

/**
 * Port fake for BC-07: known jobs answer success, unknown ones {@code _JOB_NOT_FOUND}, an outage
 * {@code _UPSTREAM_UNAVAILABLE} (the adapter's mapping, slice plan G1).
 */
public final class FakeJobPostingPort implements JobPostingPort {

  private final Map<JobPostingId, JobSnapshot> jobs = new HashMap<>();
  private boolean down;
  private int calls;

  public void put(JobSnapshot job) {
    jobs.put(job.id(), job);
  }

  public void outage(boolean value) {
    down = value;
  }

  public int calls() {
    return calls;
  }

  @Override
  public Result<JobSnapshot> findJob(JobPostingId id) {
    calls++;
    if (down) {
      return Result.failure(
          Error.unavailable(Codes.UPSTREAM_UNAVAILABLE, "job posting module unavailable"));
    }
    JobSnapshot job = jobs.get(id);
    return job == null
        ? Result.failure(Error.notFound(Codes.JOB_NOT_FOUND, "job posting not found"))
        : Result.success(job);
  }
}
