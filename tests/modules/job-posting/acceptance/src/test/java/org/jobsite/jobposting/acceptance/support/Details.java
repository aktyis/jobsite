package org.jobsite.jobposting.acceptance.support;

import java.math.BigDecimal;
import java.net.URI;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.jobsite.buildingblocks.sharedkernel.ContractType;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.WorkArrangement;
import org.jobsite.jobposting.domain.model.GenderRequirementType;
import org.jobsite.jobposting.domain.model.JobPostingDetails;
import org.jobsite.jobposting.domain.model.JobPostingDetails.LanguageInput;
import org.jobsite.jobposting.domain.model.JobPostingDetails.SkillInput;
import org.jobsite.jobposting.domain.model.SkillImportance;
import org.jobsite.jobposting.domain.model.VisibilityType;

/**
 * Builder of the structured form {@link JobPostingDetails} (package §5.1, §12 {@code
 * JobPostingRequest}). {@link #valid(LocalDate)} is a complete, valid employer form; tests change
 * one field at a time. The only place that calls the record's canonical constructor.
 */
public final class Details {

  public String title = "Senior Java Developer";
  public Language titleLanguage = Language.EN;
  public String summary = "Build and run the platform services.";
  public Language summaryLanguage = Language.EN;
  public String occupationCode = FakeTaxonomyCodeChecker.DEVELOPER;
  public List<SkillInput> requiredSkills =
      new ArrayList<>(
          List.of(
              new SkillInput(FakeTaxonomyCodeChecker.JAVA, SkillImportance.REQUIRED),
              new SkillInput(FakeTaxonomyCodeChecker.SQL, SkillImportance.PREFERRED)));
  public ContractType contractType = ContractType.FULL_TIME;
  public String educationLevel = FakeTaxonomyCodeChecker.BACHELOR;
  public Integer experienceMin = 2;
  public Integer experienceMax = 5;
  public WorkArrangement workArrangement = WorkArrangement.PHYSICAL;
  public String governorate = FakeTaxonomyCodeChecker.RAMALLAH;
  public String locality = FakeTaxonomyCodeChecker.AL_BIREH;
  public GenderRequirementType genderRequirement = GenderRequirementType.ANY;
  public String genderJustification = null;
  public Integer headcount = 2;
  public List<LanguageInput> languageRequirements =
      new ArrayList<>(
          List.of(
              new LanguageInput(Language.AR, "NATIVE"), new LanguageInput(Language.EN, "FLUENT")));
  public BigDecimal salaryMin = new BigDecimal("4000.00");
  public BigDecimal salaryMax = new BigDecimal("6000.00");
  public String salaryCurrency = "ILS";
  public LocalDate deadline;
  public boolean autoClose = true;
  public VisibilityType visibility = VisibilityType.PUBLIC;
  public String visibilityAudience = null;
  public URI externalLink = URI.create("https://careers.acme.test/jobs/42");

  private Details(LocalDate deadline) {
    this.deadline = deadline;
  }

  /** A complete, valid employer form with the given deadline. */
  public static Details valid(LocalDate deadline) {
    return new Details(deadline);
  }

  public Details title(String v) {
    title = v;
    return this;
  }

  public Details summary(String v) {
    summary = v;
    return this;
  }

  public Details occupation(String v) {
    occupationCode = v;
    return this;
  }

  public Details skills(String... codes) {
    requiredSkills = new ArrayList<>();
    for (String c : codes) {
      requiredSkills.add(new SkillInput(c, SkillImportance.REQUIRED));
    }
    return this;
  }

  public Details contractType(ContractType v) {
    contractType = v;
    return this;
  }

  public Details education(String v) {
    educationLevel = v;
    return this;
  }

  public Details work(WorkArrangement arrangement, String governorate, String locality) {
    workArrangement = arrangement;
    this.governorate = governorate;
    this.locality = locality;
    return this;
  }

  public Details gender(GenderRequirementType type, String justification) {
    genderRequirement = type;
    genderJustification = justification;
    return this;
  }

  public Details headcount(Integer v) {
    headcount = v;
    return this;
  }

  public Details languages(LanguageInput... v) {
    languageRequirements = new ArrayList<>(List.of(v));
    return this;
  }

  public Details salary(String min, String max) {
    salaryMin = min == null ? null : new BigDecimal(min);
    salaryMax = max == null ? null : new BigDecimal(max);
    return this;
  }

  public Details experience(Integer min, Integer max) {
    experienceMin = min;
    experienceMax = max;
    return this;
  }

  public Details deadline(LocalDate v, boolean autoClose) {
    deadline = v;
    this.autoClose = autoClose;
    return this;
  }

  public Details visibility(VisibilityType type, String audience) {
    visibility = type;
    visibilityAudience = audience;
    return this;
  }

  public JobPostingDetails build() {
    return new JobPostingDetails(
        title,
        titleLanguage,
        summary,
        summaryLanguage,
        occupationCode,
        List.copyOf(requiredSkills),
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
        List.copyOf(languageRequirements),
        salaryMin,
        salaryMax,
        salaryCurrency,
        deadline,
        autoClose,
        visibility,
        visibilityAudience,
        externalLink);
  }
}
