package org.jobsite.jobposting.domain.model;

import java.math.BigDecimal;
import java.net.URI;
import java.time.LocalDate;
import java.util.List;
import org.jobsite.buildingblocks.sharedkernel.ContractType;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.WorkArrangement;

/**
 * The structured employer form (package §5.1, §12). A plain carrier: it validates nothing, the
 * rules run in {@link JobPostingContent#fromDetails}.
 */
public record JobPostingDetails(
    String title,
    Language titleLanguage,
    String summary,
    Language summaryLanguage,
    String occupationCode,
    List<SkillInput> requiredSkills,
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
    List<LanguageInput> languageRequirements,
    BigDecimal salaryMin,
    BigDecimal salaryMax,
    String salaryCurrency,
    LocalDate deadline,
    boolean autoClose,
    VisibilityType visibility,
    String visibilityAudience,
    URI externalLink) {

  public record SkillInput(String skillCode, SkillImportance importance) {}

  public record LanguageInput(Language language, String levelCode) {}
}
