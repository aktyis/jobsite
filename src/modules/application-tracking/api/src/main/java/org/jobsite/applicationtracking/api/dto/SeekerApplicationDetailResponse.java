package org.jobsite.applicationtracking.api.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** One of the seeker's applications with its status history. */
public record SeekerApplicationDetailResponse(
    UUID applicationId,
    UUID jobPostingId,
    String jobTitle,
    String jobTitleLanguage,
    String employerName,
    Instant submittedAt,
    String status,
    Instant lastStatusChangeAt,
    List<StatusChangeResponse> history) {}
