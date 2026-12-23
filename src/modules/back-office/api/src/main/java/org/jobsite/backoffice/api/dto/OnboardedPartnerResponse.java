package org.jobsite.backoffice.api.dto;

import java.time.Instant;
import java.util.UUID;

/** A partner that registered. */
public record OnboardedPartnerResponse(
    UUID partnerId, String organizationName, Instant onboardedAt) {}
