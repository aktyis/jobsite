package org.jobsite.backoffice.domain.model;

import java.time.Instant;
import org.jobsite.buildingblocks.sharedkernel.PartnerId;

/** A partner as BC-08 lists it. */
public record PartnerSummary(
    PartnerId partnerId,
    String organizationName,
    String status,
    boolean molRecommended,
    Instant registeredAt) {}
