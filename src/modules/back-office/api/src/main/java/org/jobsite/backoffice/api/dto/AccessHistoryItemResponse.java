package org.jobsite.backoffice.api.dto;

import java.time.Instant;
import java.util.UUID;

/** One access history row. */
public record AccessHistoryItemResponse(
    UUID id, Instant at, String eventType, String outcome, String detail) {}
