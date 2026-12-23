package org.jobsite.backoffice.api.dto;

import java.time.Instant;
import java.util.UUID;

/** A job posting in the moderation list. */
public record PostingSummaryResponse(
    UUID jobPostingId, String title, String status, UUID employerId, Instant publishedAt) {}
