package org.jobsite.jobposting.application.query;

import java.time.Instant;
import java.util.UUID;

/** One history entry; {@code moderatorNote} is filled for an ADMIN caller only (P3-BC07-C28). */
public record StatusHistoryEntryView(
    int sequence,
    String from,
    String to,
    Instant at,
    String actor,
    UUID actorId,
    String reason,
    String moderatorNote) {}
