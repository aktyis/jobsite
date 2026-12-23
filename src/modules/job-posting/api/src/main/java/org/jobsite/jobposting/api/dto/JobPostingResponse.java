package org.jobsite.jobposting.api.dto;

import java.math.BigDecimal;
import java.net.URI;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.jobsite.jobposting.application.query.FlaggedCodeView;
import org.jobsite.jobposting.application.query.JobPostingDetailsView;
import org.jobsite.jobposting.contracts.api.LanguageRequirementView;
import org.jobsite.jobposting.contracts.api.RequiredSkillView;

/** Every field of a posting for its owner or an ADMIN; never a moderator note. */
public record JobPostingResponse(
    UUID id,
    String status,
    String sourceType,
    UUID employerId,
    UUID partnerId,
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
    List<FlaggedCodeView> flaggedCodes) {

  public static JobPostingResponse of(JobPostingDetailsView v) {
    return new JobPostingResponse(
        v.jobPostingId().value(),
        v.status(),
        v.sourceType(),
        v.employerId() == null ? null : v.employerId().value(),
        v.partnerId() == null ? null : v.partnerId().value(),
        v.externalJobRef(),
        v.sourceName(),
        v.backlinkUrl(),
        v.title(),
        v.titleLanguage(),
        v.summary(),
        v.summaryLanguage(),
        v.occupationCode(),
        v.requiredSkills(),
        v.contractType(),
        v.educationLevel(),
        v.experienceMin(),
        v.experienceMax(),
        v.workArrangement(),
        v.governorate(),
        v.locality(),
        v.genderRequirement(),
        v.genderJustification(),
        v.headcount(),
        v.languageRequirements(),
        v.salaryMin(),
        v.salaryMax(),
        v.salaryCurrency(),
        v.deadline(),
        v.autoClose(),
        v.visibility(),
        v.visibilityAudience(),
        v.externalLink(),
        v.publishedAt(),
        v.version(),
        v.flaggedCodes());
  }
}
