package org.jobsite.employer.api.dto;

/** {@code PUT /employers/{id}/profile}. */
public record UpdateCompanyProfileRequest(
    String name,
    TextRequest description,
    String industryCode,
    String companySizeCode,
    AddressRequest address,
    String website) {}
