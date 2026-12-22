package org.jobsite.partnerintegration.application.query;

import java.net.URI;
import java.time.Instant;
import org.jobsite.buildingblocks.sharedkernel.PartnerId;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;

/** One partner for its owner or an administrator; carries the technical contact. */
public record PartnerDetailsView(
    PartnerId partnerId,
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
    UserAccountId contactUserAccountId,
    String suspensionReason) {}
