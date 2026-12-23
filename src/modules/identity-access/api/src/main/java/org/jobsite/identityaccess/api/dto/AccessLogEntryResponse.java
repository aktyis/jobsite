package org.jobsite.identityaccess.api.dto;

import java.time.Instant;
import java.util.UUID;

/** One access log row (§12). */
public record AccessLogEntryResponse(
    UUID entryId,
    Instant occurredAt,
    String eventType,
    UUID userAccountId,
    UUID actorId,
    String sourceIp,
    String outcome,
    String detailCode) {}
