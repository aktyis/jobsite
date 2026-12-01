package org.jobsite.applicationtracking.contracts.events;

import java.util.Objects;
import java.util.UUID;
import org.jobsite.buildingblocks.contracts.IntegrationEvent;
import org.jobsite.buildingblocks.contracts.IntegrationEventType;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/**
 * Event Map #40 JobApplied.
 *
 * <p>Published by {@code ApplyToJob} when the outcome is {@code Submitted} (BC-13 §8.1). Partition
 * key = {@code applicationId}. {@code employerId} is a version 1 field (G-XQ-08).
 *
 * @param applicationId the application (aggregate id)
 * @param jobSeekerId the applicant
 * @param jobPostingId the job applied to
 * @param employerId the employer of the job, copied at submission
 */
@IntegrationEventType(name = "JobApplied", version = 1, aggregateType = "Application")
public record JobApplied(
    UUID applicationId, JobSeekerId jobSeekerId, JobPostingId jobPostingId, EmployerId employerId)
    implements IntegrationEvent {

  /** Rejects missing fields. */
  public JobApplied {
    Objects.requireNonNull(applicationId, "applicationId");
    Objects.requireNonNull(jobSeekerId, "jobSeekerId");
    Objects.requireNonNull(jobPostingId, "jobPostingId");
    Objects.requireNonNull(employerId, "employerId");
  }

  @Override
  public String aggregateId() {
    return applicationId.toString();
  }
}
