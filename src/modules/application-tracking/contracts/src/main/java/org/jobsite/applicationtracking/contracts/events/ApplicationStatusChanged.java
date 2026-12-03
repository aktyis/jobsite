package org.jobsite.applicationtracking.contracts.events;

import java.util.Objects;
import java.util.UUID;
import org.jobsite.buildingblocks.contracts.IntegrationEvent;
import org.jobsite.buildingblocks.contracts.IntegrationEventType;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/**
 * Event Map #41 ApplicationStatusChanged.
 *
 * <p>Published by {@code OpenApplication} (if the status changed), {@code ChangeApplicationStatus},
 * {@code WithdrawApplication} and {@code CloseApplication} (BC-13 §8.1). Never published when the
 * status does not change. Status values are {@code ApplicationStatus} names ({@code SUBMITTED},
 * {@code VIEWED}, {@code SHORTLISTED}, {@code HIRED}, {@code REJECTED}, {@code WITHDRAWN}, {@code
 * CLOSED}). Partition key = {@code applicationId}. {@code jobSeekerId}, {@code jobPostingId} and
 * {@code employerId} are version 1 fields (G-XQ-08).
 *
 * @param applicationId the application (aggregate id)
 * @param oldStatus the status before the change
 * @param newStatus the status after the change
 * @param jobSeekerId the applicant; {@code null} only if the application was purged (INV-BC13-15).
 *     Consumers then derive no seeker-specific effect (e.g. BC-10 records no seeker activity and no
 *     signal; contracts review CX-09)
 * @param jobPostingId the job
 * @param employerId the employer of the job
 */
@IntegrationEventType(name = "ApplicationStatusChanged", version = 1, aggregateType = "Application")
public record ApplicationStatusChanged(
    UUID applicationId,
    String oldStatus,
    String newStatus,
    JobSeekerId jobSeekerId,
    JobPostingId jobPostingId,
    EmployerId employerId)
    implements IntegrationEvent {

  /** Rejects missing fields; {@code jobSeekerId} may be {@code null} after purge. */
  public ApplicationStatusChanged {
    Objects.requireNonNull(applicationId, "applicationId");
    Objects.requireNonNull(oldStatus, "oldStatus");
    Objects.requireNonNull(newStatus, "newStatus");
    Objects.requireNonNull(jobPostingId, "jobPostingId");
    Objects.requireNonNull(employerId, "employerId");
  }

  @Override
  public String aggregateId() {
    return applicationId.toString();
  }
}
