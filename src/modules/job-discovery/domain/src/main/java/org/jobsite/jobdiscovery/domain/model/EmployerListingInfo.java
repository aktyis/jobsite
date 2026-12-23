package org.jobsite.jobdiscovery.domain.model;

import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;

/** What the listing needs from the BC-05 public profile. */
public record EmployerListingInfo(
    EmployerId employerId,
    String companyName,
    DocumentId logoDocumentId,
    String industryCode,
    boolean hasVerifiedBadge) {}
