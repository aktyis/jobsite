package org.jobsite.partnerintegration.api.dto;

import java.net.URI;
import java.time.Instant;
import java.util.UUID;

/** GET /partners/{id}: the partner with its technical contact, for its owner or an ADMIN. */
public record PartnerResponse(
    UUID partnerId,
    String status,
    String organizationName,
    URI website,
    boolean molRecommended,
    Integer activeMappingVersion,
    Instant registeredAt,
    Instant approvedAt,
    String contactName,
    String contactEmail,
    String contactPhone,
    String suspensionReason) {}
