package org.jobsite.jobposting.contracts.api;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * A posting in the admin list (package §9.3).
 *
 * @param jobPostingId the posting
 * @param title title
 * @param status status name
 * @param sourceType {@code EMPLOYER} or {@code PARTNER}
 * @param employerId owning employer, may be {@code null}
 * @param partnerId source partner, may be {@code null}
 * @param sourceName partner source name, may be {@code null}
 * @param deadline application deadline
 * @param publishedAt last publication time, may be {@code null}
 * @param hasFlaggedCodes whether retired taxonomy codes are flagged
 */
public record JobPostingAdminSummary(
    UUID jobPostingId,
    String title,
    String status,
    String sourceType,
    UUID employerId,
    UUID partnerId,
    String sourceName,
    LocalDate deadline,
    Instant publishedAt,
    boolean hasFlaggedCodes) {}
