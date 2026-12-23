package org.jobsite.notification.application.command;

import java.util.Objects;
import java.util.Optional;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.notification.domain.model.JobInfo;
import org.jobsite.notification.domain.model.NotificationErrors;
import org.jobsite.notification.domain.port.JobInfoPort;

/** The job title shown in notifications; an unknown job gets a neutral fallback (Q-BC15-P08). */
public final class JobTitles {

  /** Shown when the job is unknown (deleted or not yet visible). */
  public static final String FALLBACK = "Job posting / إعلان وظيفة";

  private final JobInfoPort jobs;

  public JobTitles(JobInfoPort jobs) {
    this.jobs = Objects.requireNonNull(jobs, "jobs");
  }

  /** The title; an outage is a UNAVAILABLE failure (inbox retry). */
  public Result<String> titleOf(JobPostingId job) {
    Result<Optional<JobInfo>> found = jobs.find(job);
    if (found.isFailure()) {
      return Result.failure(NotificationErrors.lookupUnavailable());
    }
    return Result.success(
        found.value().map(JobInfo::title).filter(t -> !t.isBlank()).orElse(FALLBACK));
  }
}
