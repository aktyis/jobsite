package org.jobsite.matching.api.dto;

import java.time.Instant;
import java.util.UUID;

/** One shortlisted candidate with the current card. */
public record ShortlistEntryResponse(
    UUID jobSeekerId,
    String origin,
    Integer rankAtGeneration,
    Instant addedAt,
    CandidateCardResponse card) {}
