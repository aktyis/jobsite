package org.jobsite.jobseekerprofile.api.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** One AccountDeletion process for the admin dashboard (SAGA-AD-4); no personal data. */
public record AccountDeletionAdminResponse(
    UUID jobSeekerId,
    String state,
    Instant requestedAt,
    Instant deadlineAt,
    Instant legalDeadlineAt,
    List<String> acknowledgedContexts,
    List<String> missingContexts,
    int retryCount,
    Instant lastRetryAt,
    Instant escalatedAt) {}
