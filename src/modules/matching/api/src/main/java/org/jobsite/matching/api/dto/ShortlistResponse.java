package org.jobsite.matching.api.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** The shortlist of a job. */
public record ShortlistResponse(
    UUID jobPostingId,
    Instant generatedAt,
    Integer policyVersion,
    boolean activeView,
    List<ShortlistEntryResponse> entries) {}
