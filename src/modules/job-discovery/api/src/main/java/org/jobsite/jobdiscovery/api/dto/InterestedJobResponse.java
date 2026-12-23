package org.jobsite.jobdiscovery.api.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** A saved job; {@code expired} and {@code available} mark jobs that are no longer open. */
public record InterestedJobResponse(
    UUID jobPostingId,
    String title,
    String companyName,
    String status,
    boolean available,
    boolean expired,
    LocalDate deadline,
    Instant savedAt) {}
