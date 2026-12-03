package org.jobsite.jobposting.contracts.api;

import java.math.BigDecimal;
import java.net.URI;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.PartnerId;

/**
 * A job posting (package §9.3). {@code legalJustification} is not exposed.
 *
 * @param jobPostingId the posting
 * @param status status name
 * @param sourceType {@code EMPLOYER} or {@code PARTNER}
 * @param employerId owning employer, {@code null} for partner postings
 * @param partnerId source partner, {@code null} for employer postings
 * @param externalJobRef partner reference, may be {@code null}
 * @param sourceName partner source name, may be {@code null}
 * @param backlinkUrl partner backlink, may be {@code null}
 * @param title title
 * @param titleLanguage language code of the title
 * @param summary summary
 * @param summaryLanguage language code of the summary
 * @param occupationCode {@code OccupationCode} value, may be {@code null}
 * @param requiredSkills required skills
 * @param contractType {@code ContractType} name
 * @param educationLevel {@code EDUCATION_LEVEL} code, may be {@code null}
 * @param experienceMin minimum years, may be {@code null}
 * @param experienceMax maximum years, may be {@code null}
 * @param workArrangement {@code WorkArrangement} name
 * @param governorate governorate code, may be {@code null}
 * @param locality locality code, may be {@code null}
 * @param genderRequirement gender requirement name
 * @param headcount number of openings
 * @param languageRequirements language requirements
 * @param salaryMin salary lower bound, may be {@code null}
 * @param salaryMax salary upper bound, may be {@code null}
 * @param salaryCurrency ISO 4217 currency code, may be {@code null}
 * @param deadline application deadline
 * @param autoClose whether the posting closes automatically at the deadline
 * @param visibility visibility name
 * @param visibilityAudience audience of a restricted visibility, may be {@code null}
 * @param externalLink external application link, may be {@code null}
 * @param publishedAt last publication time, may be {@code null}
 * @param searchable status ACTIVE and visibility PUBLIC
 */
public record JobPostingView(
    JobPostingId jobPostingId,
    String status,
    String sourceType,
    EmployerId employerId,
    PartnerId partnerId,
    String externalJobRef,
    String sourceName,
    URI backlinkUrl,
    String title,
    String titleLanguage,
    String summary,
    String summaryLanguage,
    String occupationCode,
    List<RequiredSkillView> requiredSkills,
    String contractType,
    String educationLevel,
    Integer experienceMin,
    Integer experienceMax,
    String workArrangement,
    String governorate,
    String locality,
    String genderRequirement,
    int headcount,
    List<LanguageRequirementView> languageRequirements,
    BigDecimal salaryMin,
    BigDecimal salaryMax,
    String salaryCurrency,
    LocalDate deadline,
    boolean autoClose,
    String visibility,
    String visibilityAudience,
    URI externalLink,
    Instant publishedAt,
    boolean searchable) {}
