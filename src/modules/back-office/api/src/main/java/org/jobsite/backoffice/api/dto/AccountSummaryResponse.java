package org.jobsite.backoffice.api.dto;

import java.time.Instant;
import java.util.UUID;

/** A job seeker or employer account. */
public record AccountSummaryResponse(
    UUID id,
    String displayName,
    String status,
    String verificationStatus,
    int memberCount,
    Instant registeredAt) {}
