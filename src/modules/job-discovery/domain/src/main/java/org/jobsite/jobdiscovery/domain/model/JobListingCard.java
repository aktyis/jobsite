package org.jobsite.jobdiscovery.domain.model;

import java.math.BigDecimal;
import java.net.URI;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** A job as shown in lists (package 10). */
public record JobListingCard(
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
    Integer matchPercentage,
    boolean saved) {

  /** The same card with a match percentage. */
  public JobListingCard withMatchPercentage(Integer percentage) {
    return new JobListingCard(
        jobPostingId,
        title,
        companyName,
        logoUrl,
        hasVerifiedBadge,
        governorate,
        locality,
        workArrangement,
        contractType,
        salaryMin,
        salaryMax,
        salaryCurrency,
        deadline,
        publishedAt,
        postingSourceType,
        sourceName,
        backlinkUrl,
        percentage,
        saved);
  }

  /** The same card with the saved flag. */
  public JobListingCard withSaved(boolean flag) {
    return new JobListingCard(
        jobPostingId,
        title,
        companyName,
        logoUrl,
        hasVerifiedBadge,
        governorate,
        locality,
        workArrangement,
        contractType,
        salaryMin,
        salaryMax,
        salaryCurrency,
        deadline,
        publishedAt,
        postingSourceType,
        sourceName,
        backlinkUrl,
        matchPercentage,
        flag);
  }
}
