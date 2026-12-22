package org.jobsite.partnerintegration.api.dto;

import java.util.UUID;

/** 201 answer of POST /partners. */
public record RegisterPartnerResponse(UUID partnerId, String status) {}
