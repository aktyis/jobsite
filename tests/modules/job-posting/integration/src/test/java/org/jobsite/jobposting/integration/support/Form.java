package org.jobsite.jobposting.integration.support;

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
 * A complete, valid employer form for the integration tests, as {@link JobPostingDetails} (command
 * seeding) and as the §12 {@code JobPostingRequest} JSON (REST). Codes are those of {@link
 * FakeUpstreamTaxonomyReader}.
 */
public final class Form {

  public String title = "Backend Developer";
  public String summary = "Build services for the job site.";
  public String occupationCode = FakeUpstreamTaxonomyReader.DEVELOPER;
  public List<SkillInput> skills =
      new ArrayList<>(
          List.of(
              new SkillInput(FakeUpstreamTaxonomyReader.JAVA, SkillImportance.REQUIRED),
              new SkillInput(FakeUpstreamTaxonomyReader.SQL, SkillImportance.PREFERRED)));
  public ContractType contractType = ContractType.FULL_TIME;
  public String educationLevel = FakeUpstreamTaxonomyReader.BACHELOR;
  public WorkArrangement workArrangement = WorkArrangement.PHYSICAL;
  public String governorate = FakeUpstreamTaxonomyReader.RAMALLAH;
  public String locality = FakeUpstreamTaxonomyReader.AL_BIREH;
  public List<LanguageInput> languages =
      new ArrayList<>(
          List.of(
              new LanguageInput(Language.AR, "NATIVE"), new LanguageInput(Language.EN, "FLUENT")));
  public BigDecimal salaryMin = new BigDecimal("3500.00");
  public BigDecimal salaryMax = new BigDecimal("5500.00");
  public LocalDate deadline;
  public boolean autoClose = true;
  public VisibilityType visibility = VisibilityType.PUBLIC;
  public String visibilityAudience = null;

  public Form(LocalDate deadline) {
    this.deadline = deadline;
  }

  public Form title(String v) {
    title = v;
    return this;
  }

  public Form deadline(LocalDate v, boolean auto) {
    deadline = v;
    autoClose = auto;
    return this;
  }

  public Form location(String gov, String loc) {
    governorate = gov;
    locality = loc;
    return this;
  }

  public Form skills(String... codes) {
    skills = new ArrayList<>();
    for (String c : codes) {
      skills.add(new SkillInput(c, SkillImportance.REQUIRED));
    }
    return this;
  }

  public Form occupation(String v) {
    occupationCode = v;
    return this;
  }

  public JobPostingDetails details() {
    return new JobPostingDetails(
        title,
        Language.EN,
        summary,
        Language.EN,
        occupationCode,
        List.copyOf(skills),
        contractType,
        educationLevel,
        1,
        4,
        workArrangement,
        governorate,
        locality,
        GenderRequirementType.ANY,
        null,
        3,
        List.copyOf(languages),
        salaryMin,
        salaryMax,
        "ILS",
        deadline,
        autoClose,
        visibility,
        visibilityAudience,
        URI.create("https://careers.example.test/jobs/1"));
  }

  private static String q(String s) {
    return s == null ? "null" : "\"" + s.replace("\"", "\\\"") + "\"";
  }

  /** The §12 {@code JobPostingRequest} body. */
  public String json() {
    StringBuilder skillsJson = new StringBuilder("[");
    for (int i = 0; i < skills.size(); i++) {
      if (i > 0) {
        skillsJson.append(',');
      }
      skillsJson
          .append("{\"skillCode\":")
          .append(q(skills.get(i).skillCode()))
          .append(",\"importance\":")
          .append(q(skills.get(i).importance().name()))
          .append('}');
    }
    skillsJson.append(']');
    StringBuilder langs = new StringBuilder("[");
    for (int i = 0; i < languages.size(); i++) {
      if (i > 0) {
        langs.append(',');
      }
      langs
          .append("{\"language\":")
          .append(q(languages.get(i).language().name()))
          .append(",\"levelCode\":")
          .append(q(languages.get(i).levelCode()))
          .append('}');
    }
    langs.append(']');
    return "{"
        + "\"title\":"
        + q(title)
        + ",\"titleLanguage\":\"EN\""
        + ",\"summary\":"
        + q(summary)
        + ",\"summaryLanguage\":\"EN\""
        + ",\"occupationCode\":"
        + q(occupationCode)
        + ",\"requiredSkills\":"
        + skillsJson
        + ",\"contractType\":"
        + q(contractType == null ? null : contractType.name())
        + ",\"educationLevel\":"
        + q(educationLevel)
        + ",\"experienceMin\":1,\"experienceMax\":4"
        + ",\"workArrangement\":"
        + q(workArrangement.name())
        + ",\"governorate\":"
        + q(governorate)
        + ",\"locality\":"
        + q(locality)
        + ",\"genderRequirement\":\"ANY\""
        + ",\"genderJustification\":null"
        + ",\"headcount\":3"
        + ",\"languageRequirements\":"
        + langs
        + ",\"salaryMin\":"
        + (salaryMin == null ? "null" : salaryMin.toPlainString())
        + ",\"salaryMax\":"
        + (salaryMax == null ? "null" : salaryMax.toPlainString())
        + ",\"salaryCurrency\":\"ILS\""
        + ",\"deadline\":"
        + q(deadline.toString())
        + ",\"autoClose\":"
        + autoClose
        + ",\"visibility\":"
        + q(visibility.name())
        + ",\"visibilityAudience\":"
        + q(visibilityAudience)
        + ",\"externalLink\":\"https://careers.example.test/jobs/1\""
        + "}";
  }
}
