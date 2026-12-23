package org.jobsite.jobdiscovery.api.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.math.BigDecimal;
import java.net.URI;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** A job detail page: the card fields, the description, SEO data and the JSON-LD string. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record JobDetailResponse(
    UUID jobPostingId,
    String title,
    String companyName,
    URI logoUrl,
    boolean hasVerifiedBadge,
    String governorate,
    String locality,
    String workArrangement,
    String contractType,
    BigDecimal salaryMin,
    BigDecimal salaryMax,
    String salaryCurrency,
    LocalDate deadline,
    Instant publishedAt,
    String postingSourceType,
    String sourceName,
    URI backlinkUrl,
    String summary,
    List<String> skillCodes,
    String educationLevel,
    Integer experienceMin,
    Integer experienceMax,
    String occupationCode,
    String sectorCode,
    SeoResponse seo,
    String schemaOrgJsonLd,
    Integer matchPercentage) {}
