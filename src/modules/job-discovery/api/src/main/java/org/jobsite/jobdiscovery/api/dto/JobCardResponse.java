package org.jobsite.jobdiscovery.api.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.math.BigDecimal;
import java.net.URI;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** A job in a list. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record JobCardResponse(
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
    Integer matchPercentage) {}
