package org.jobsite.backoffice.domain.model;

import java.time.Instant;
import java.util.UUID;

/** One entry of a posting's status history (mirror of BC-07's view, without the free text). */
public record PostingStatusChange(
    int sequence, String fromStatus, String toStatus, Instant at, String actorType, UUID actorId) {}
