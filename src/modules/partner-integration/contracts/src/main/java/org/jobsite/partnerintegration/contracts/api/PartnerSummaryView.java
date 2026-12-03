package org.jobsite.partnerintegration.contracts.api;

import java.net.URI;
import java.time.Instant;
import org.jobsite.buildingblocks.sharedkernel.PartnerId;

/**
 * Summary of a partner job site.
 *
 * @param partnerId the partner id
 * @param organizationName the organisation's name
 * @param website the partner website
 * @param status REGISTERED, APPROVED or SUSPENDED
 * @param molRecommended whether MoL recommended the partner (FR-97)
 * @param activeMappingVersion the active data mapping version; {@code null} if none
 * @param registeredAt registration time
 * @param approvedAt approval time; {@code null} if never approved
 */
public record PartnerSummaryView(
    PartnerId partnerId,
    String organizationName,
    URI website,
    String status,
    boolean molRecommended,
    Integer activeMappingVersion,
    Instant registeredAt,
    Instant approvedAt) {}
