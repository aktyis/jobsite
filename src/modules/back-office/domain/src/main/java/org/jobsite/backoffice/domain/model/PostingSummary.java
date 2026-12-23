package org.jobsite.backoffice.domain.model;

import java.time.Instant;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;

/** A job posting in the moderation list. */
public record PostingSummary(
    JobPostingId jobPostingId,
    String title,
    String status,
    EmployerId employerId,
    Instant publishedAt) {}
