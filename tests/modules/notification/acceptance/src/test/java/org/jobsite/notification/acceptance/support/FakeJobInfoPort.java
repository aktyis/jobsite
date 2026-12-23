package org.jobsite.notification.acceptance.support;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.notification.domain.model.JobInfo;
import org.jobsite.notification.domain.port.JobInfoPort;

/** Port fake (BC-07 reader): job / partner job (employer null) / empty / UNAVAILABLE. */
public final class FakeJobInfoPort implements JobInfoPort {

  private final Map<JobPostingId, JobInfo> jobs = new HashMap<>();
  private boolean unavailable;
  private int calls;

  @Override
  public Result<Optional<JobInfo>> find(JobPostingId id) {
    calls++;
    if (unavailable) {
      return Result.failure(
          Error.unavailable(Codes.RECIPIENT_LOOKUP_UNAVAILABLE, "job reader down (test)"));
    }
    return Result.success(Optional.ofNullable(jobs.get(id)));
  }

  public void put(JobInfo job) {
    jobs.put(job.id(), job);
  }

  public void unavailable(boolean value) {
    this.unavailable = value;
  }

  public int calls() {
    return calls;
  }
}
