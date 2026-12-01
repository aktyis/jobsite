package org.jobsite.applicationtracking.contracts.events;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.jobsite.buildingblocks.contracts.IntegrationEvent;
import org.jobsite.buildingblocks.contracts.IntegrationEventType;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/**
 * Event Map #42 CandidateHired.
 *
 * <p>Published by {@code ChangeApplicationStatus(HIRED)}, after the matching #41 in the same
 * transaction (BC-13 §8.1, BC13-Q04). Partition key = {@code applicationId}.
 *
 * @param applicationId the application (aggregate id)
 * @param jobSeekerId the hired applicant
 * @param jobPostingId the job
 * @param hiredAt when the employer marked the candidate as hired
 */
@IntegrationEventType(name = "CandidateHired", version = 1, aggregateType = "Application")
public record CandidateHired(
    UUID applicationId, JobSeekerId jobSeekerId, JobPostingId jobPostingId, Instant hiredAt)
    implements IntegrationEvent {

  /** Rejects missing fields. */
  public CandidateHired {
    Objects.requireNonNull(applicationId, "applicationId");
    Objects.requireNonNull(jobSeekerId, "jobSeekerId");
    Objects.requireNonNull(jobPostingId, "jobPostingId");
    Objects.requireNonNull(hiredAt, "hiredAt");
  }

  @Override
  public String aggregateId() {
    return applicationId.toString();
  }
}
