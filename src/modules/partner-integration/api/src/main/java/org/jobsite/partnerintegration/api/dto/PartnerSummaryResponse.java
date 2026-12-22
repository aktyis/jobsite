package org.jobsite.partnerintegration.api.dto;

import java.net.URI;
import java.time.Instant;
import java.util.UUID;

/** A partner in the directory list; no contact data. */
public record PartnerSummaryResponse(
    UUID partnerId,
    String organizationName,
    URI website,
    String status,
    boolean molRecommended,
    Integer activeMappingVersion,
    Instant registeredAt,
    Instant approvedAt) {}
