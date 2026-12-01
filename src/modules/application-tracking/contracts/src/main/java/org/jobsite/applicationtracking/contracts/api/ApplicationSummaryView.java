package org.jobsite.applicationtracking.contracts.api;

import java.time.Instant;
import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/**
 * An application without personal data (package §9.3).
 *
 * @param applicationId the application
 * @param jobSeekerId the applicant; {@code null} after purge (G-XQ-17)
 * @param jobPostingId the job
 * @param employerId the employer of the job
 * @param status {@code ApplicationStatus} name
 * @param submittedAt submission time
 * @param lastStatusChangeAt time of the latest status change (equals {@code submittedAt} if none)
 */
public record ApplicationSummaryView(
    UUID applicationId,
    JobSeekerId jobSeekerId,
    JobPostingId jobPostingId,
    EmployerId employerId,
    String status,
    Instant submittedAt,
    Instant lastStatusChangeAt) {}
