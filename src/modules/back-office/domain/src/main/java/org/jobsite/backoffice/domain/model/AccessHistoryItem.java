package org.jobsite.backoffice.domain.model;

import java.time.Instant;
import java.util.UUID;

/** One row of an account's access history; no IP address (privacy). */
public record AccessHistoryItem(
    UUID id, Instant at, String eventType, String outcome, String detail) {}
