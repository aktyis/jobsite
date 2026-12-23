package org.jobsite.employer.api.dto;

/** {@code PUT /employers/{id}/registration/step-2}. */
public record RegistrationStep2Request(
    String website,
    String industryCode,
    String companySizeCode,
    AddressRequest address,
    TextRequest description) {}
