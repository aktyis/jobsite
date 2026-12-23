package org.jobsite.backoffice.domain.model;

import java.time.Instant;
import org.jobsite.buildingblocks.sharedkernel.PartnerId;

/** A partner that registered and waits for approval (from #34). */
public record OnboardedPartnerEntry(
    PartnerId partnerId, String organizationName, Instant onboardedAt) {}
