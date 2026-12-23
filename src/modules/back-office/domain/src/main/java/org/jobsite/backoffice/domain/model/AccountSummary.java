package org.jobsite.backoffice.domain.model;

import java.time.Instant;
import java.util.UUID;

/** A job seeker or employer in an admin list. */
public record AccountSummary(
    UUID id,
    String displayName,
    String status,
    String verificationStatus,
    int memberCount,
    Instant registeredAt) {}
