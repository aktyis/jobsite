package org.jobsite.jobposting.application.query;

import java.math.BigDecimal;
import java.net.URI;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.PartnerId;
import org.jobsite.jobposting.contracts.api.LanguageRequirementView;
import org.jobsite.jobposting.contracts.api.RequiredSkillView;

/** Every field of a posting for the owner and ADMIN (GetJobPosting); never a moderator note. */
public record JobPostingDetailsView(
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
    String genderJustification,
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
    long version,
    List<FlaggedCodeView> flaggedCodes) {}
