package org.jobsite.jobposting.api.dto;

import java.math.BigDecimal;
import java.net.URI;
import java.time.LocalDate;
import java.util.List;
import org.jobsite.buildingblocks.sharedkernel.ContractType;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.WorkArrangement;
import org.jobsite.jobposting.domain.model.GenderRequirementType;
import org.jobsite.jobposting.domain.model.JobPostingDetails;
import org.jobsite.jobposting.domain.model.SkillImportance;
import org.jobsite.jobposting.domain.model.VisibilityType;

/** Body of POST and PUT {@code /api/v1/job-postings} (package §12). Validation is the domain's. */
public record JobPostingRequest(
    String title,
    Language titleLanguage,
    String summary,
    Language summaryLanguage,
    String occupationCode,
    List<Skill> requiredSkills,
    ContractType contractType,
    String educationLevel,
    Integer experienceMin,
    Integer experienceMax,
    WorkArrangement workArrangement,
    String governorate,
    String locality,
    GenderRequirementType genderRequirement,
    String genderJustification,
    Integer headcount,
    List<Lang> languageRequirements,
    BigDecimal salaryMin,
    BigDecimal salaryMax,
    String salaryCurrency,
    LocalDate deadline,
    Boolean autoClose,
    VisibilityType visibility,
    String visibilityAudience,
    URI externalLink) {

  /** A required skill. */
  public record Skill(String skillCode, SkillImportance importance) {}

  /** A language requirement. */
  public record Lang(Language language, String levelCode) {}

  public JobPostingDetails toDetails() {
    return new JobPostingDetails(
        title,
        titleLanguage,
        summary,
        summaryLanguage,
        occupationCode,
        requiredSkills == null
            ? null
            : requiredSkills.stream()
                .map(s -> new JobPostingDetails.SkillInput(s.skillCode(), s.importance()))
                .toList(),
        contractType,
        educationLevel,
        experienceMin,
        experienceMax,
        workArrangement,
        governorate,
        locality,
        genderRequirement,
        genderJustification,
        headcount,
        languageRequirements == null
            ? null
            : languageRequirements.stream()
                .map(l -> new JobPostingDetails.LanguageInput(l.language(), l.levelCode()))
                .toList(),
        salaryMin,
        salaryMax,
        salaryCurrency,
        deadline,
        autoClose == null || autoClose,
        visibility,
        visibilityAudience,
        externalLink);
  }
}
