package org.jobsite.taxonomy.api.dto;

import java.time.Instant;
import java.util.UUID;

/** A proposal of the open change set. */
public record ProposedChangeResponse(
    UUID proposalId,
    String itemType,
    String code,
    String changeType,
    UUID proposedBy,
    Instant proposedAt) {}
