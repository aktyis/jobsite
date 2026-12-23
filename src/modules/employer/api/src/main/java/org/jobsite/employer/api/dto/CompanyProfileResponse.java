package org.jobsite.employer.api.dto;

import java.util.List;
import java.util.UUID;

/** The public company page (AC-18): no contact data. */
public record CompanyProfileResponse(
    UUID employerId,
    String name,
    String description,
    String descriptionLanguage,
    String industryCode,
    String companySizeCode,
    String governorate,
    String locality,
    String website,
    String logoUrl,
    List<String> imageUrls,
    boolean verifiedBadge) {}
