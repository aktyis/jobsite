package org.jobsite.backoffice.api.dto;

import java.time.Instant;
import java.util.UUID;

/** One status change of a posting. */
public record PostingStatusChangeResponse(
    int sequence, String fromStatus, String toStatus, Instant at, String actorType, UUID actorId) {}
