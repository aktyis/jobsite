package org.jobsite.jobdiscovery.domain.model;

import java.math.BigDecimal;
import java.net.URI;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;

/**
 * The search read model of one posting (package 5.1). Immutable; the ordering guards of INV-BC12-02
 * are the methods {@link #applyIfNewer}, {@link #markStatus}, {@link #withDeadline}, {@link
 * #withEmployer} and {@link #withBadge}.
 */
public record JobListingDocument(
    JobPostingId jobPostingId,
    String status,
    String visibility,
    boolean searchable,
    String title,
    String titleLanguage,
    String summary,
    EmployerId employerId,
    String companyName,
    URI logoUrl,
    boolean hasVerifiedBadge,
    Instant badgeEventAt,
    String sectorCode,
    String governorate,
    String locality,
    String workArrangement,
    String contractType,
    BigDecimal salaryMin,
    BigDecimal salaryMax,
    String salaryCurrency,
    String occupationCode,
    List<String> skillCodes,
    String educationLevel,
    Integer educationRank,
    Integer experienceMin,
    Integer experienceMax,
    LocalDate deadline,
    Instant publishedAt,
    String postingSourceType,
    String sourceName,
    URI backlinkUrl,
    String schemaOrgJsonLd,
    Instant lastEventAt) {

  public static final String ACTIVE = "ACTIVE";
  public static final String PUBLIC = "PUBLIC";

  public JobListingDocument {
    Objects.requireNonNull(jobPostingId, "jobPostingId");
    Objects.requireNonNull(lastEventAt, "lastEventAt");
    // the index keeps milliseconds; truncating here makes memory and index agree
    lastEventAt = lastEventAt.truncatedTo(java.time.temporal.ChronoUnit.MILLIS);
    badgeEventAt =
        badgeEventAt == null
            ? null
            : badgeEventAt.truncatedTo(java.time.temporal.ChronoUnit.MILLIS);
    publishedAt =
        publishedAt == null ? null : publishedAt.truncatedTo(java.time.temporal.ChronoUnit.MILLIS);
    companyName = companyName == null ? "" : companyName;
    skillCodes = skillCodes == null ? List.of() : List.copyOf(skillCodes);
  }

  /** INV-BC12-01: searchable = the posting is ACTIVE and PUBLIC. */
  public static boolean isSearchable(String status, String visibility) {
    return ACTIVE.equals(status) && PUBLIC.equals(visibility);
  }

  /**
   * Builds the listing from what the readers say (package 7). {@code employer} is {@code null} for
   * a partner posting or an unknown employer: the company name is then the source name, or empty.
   * The searchable flag is derived here, never taken from the reader.
   */
  public static JobListingDocument of(
      JobPostingSnapshot s,
      EmployerListingInfo employer,
      URI logoUrl,
      Integer educationRank,
      String schemaOrgJsonLd,
      Instant eventAt) {
    String company;
    if (employer != null) {
      company = employer.companyName();
    } else {
      company = s.sourceName();
    }
    return new JobListingDocument(
        s.jobPostingId(),
        s.status(),
        s.visibility(),
        isSearchable(s.status(), s.visibility()),
        s.title(),
        s.titleLanguage(),
        s.summary(),
        s.employerId(),
        company,
        employer == null ? null : logoUrl,
        employer != null && employer.hasVerifiedBadge(),
        null,
        employer == null ? null : employer.industryCode(),
        s.governorate(),
        s.locality(),
        s.workArrangement(),
        s.contractType(),
        s.salaryMin(),
        s.salaryMax(),
        s.salaryCurrency(),
        s.occupationCode(),
        s.skillCodes(),
        s.educationLevel(),
        educationRank,
        s.experienceMin(),
        s.experienceMax(),
        s.deadline(),
        s.publishedAt(),
        s.sourceType(),
        s.sourceName(),
        s.backlinkUrl(),
        schemaOrgJsonLd,
        eventAt);
  }

  /** The incoming document unless it is older than this one (equal applies, INV-BC12-02). */
  public JobListingDocument applyIfNewer(JobListingDocument incoming) {
    return incoming.lastEventAt.isBefore(lastEventAt) ? this : incoming;
  }

  /** The same listing carrying the guard of the badge from another document. */
  public JobListingDocument withBadgeEventAt(Instant at) {
    return copy(
        status,
        visibility,
        searchable,
        deadline,
        companyName,
        logoUrl,
        sectorCode,
        hasVerifiedBadge,
        at,
        lastEventAt);
  }

  /**
   * Status events always apply and hide at once. They do not move the content guard: a later status
   * event must not make a fresher content snapshot (#22, #23) look old.
   */
  public JobListingDocument markStatus(String newStatus, Instant eventAt) {
    return copy(
        newStatus,
        visibility,
        isSearchable(newStatus, visibility),
        deadline,
        companyName,
        logoUrl,
        sectorCode,
        hasVerifiedBadge,
        badgeEventAt,
        lastEventAt);
  }

  /** A deadline extension always applies and, like a status event, leaves the content guard. */
  public JobListingDocument withDeadline(LocalDate newDeadline, Instant eventAt) {
    return copy(
        status,
        visibility,
        searchable,
        newDeadline,
        companyName,
        logoUrl,
        sectorCode,
        hasVerifiedBadge,
        badgeEventAt,
        lastEventAt);
  }

  /** New employer data; the badge follows only when the event is not older than the last badge. */
  public JobListingDocument withEmployer(
      EmployerListingInfo info, URI newLogoUrl, Instant eventAt) {
    boolean applies = badgeEventAt == null || !eventAt.isBefore(badgeEventAt);
    return copy(
        status,
        visibility,
        searchable,
        deadline,
        info.companyName(),
        newLogoUrl,
        info.industryCode(),
        applies ? info.hasVerifiedBadge() : hasVerifiedBadge,
        applies ? eventAt : badgeEventAt,
        lastEventAt);
  }

  /** The badge is ignored when the event is older than the last badge event (equal applies). */
  public JobListingDocument withBadge(boolean badge, Instant eventAt) {
    if (badgeEventAt != null && eventAt.isBefore(badgeEventAt)) {
      return this;
    }
    return copy(
        status,
        visibility,
        searchable,
        deadline,
        companyName,
        logoUrl,
        sectorCode,
        badge,
        eventAt,
        lastEventAt);
  }

  private JobListingDocument copy(
      String newStatus,
      String newVisibility,
      boolean newSearchable,
      LocalDate newDeadline,
      String newCompany,
      URI newLogo,
      String newSector,
      boolean newBadge,
      Instant newBadgeEventAt,
      Instant newLastEventAt) {
    return new JobListingDocument(
        jobPostingId,
        newStatus,
        newVisibility,
        newSearchable,
        title,
        titleLanguage,
        summary,
        employerId,
        newCompany,
        newLogo,
        newBadge,
        newBadgeEventAt,
        newSector,
        governorate,
        locality,
        workArrangement,
        contractType,
        salaryMin,
        salaryMax,
        salaryCurrency,
        occupationCode,
        skillCodes,
        educationLevel,
        educationRank,
        experienceMin,
        experienceMax,
        newDeadline,
        publishedAt,
        postingSourceType,
        sourceName,
        backlinkUrl,
        schemaOrgJsonLd,
        newLastEventAt);
  }

  /** The card shown in lists. */
  public JobListingCard toCard() {
    return new JobListingCard(
        jobPostingId.value(),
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
        null,
        false);
  }
}
