package org.jobsite.partnerintegration.api.dto;

/**
 * POST /partners body; every value is validated by the domain (400
 * PARTNER_INTEGRATION_VALIDATION_FAILED).
 */
public record RegisterPartnerRequest(
    String organizationName,
    String website,
    String contactName,
    String contactEmail,
    String contactPhone) {}
