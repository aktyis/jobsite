package org.jobsite.jobposting.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.jobposting.acceptance.support.ResultAssertions.assertSuccess;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.lang.reflect.RecordComponent;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import org.jobsite.buildingblocks.sharedkernel.ContractType;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.schemaorg.CanonicalJobPosting;
import org.jobsite.jobposting.acceptance.support.Canonical;
import org.jobsite.jobposting.acceptance.support.JobPostingHarness;
import org.jobsite.jobposting.acceptance.support.JobPostingHarness.Emp;
import org.jobsite.jobposting.application.command.ChangeVisibilityCommand;
import org.jobsite.jobposting.application.command.PauseJobPostingCommand;
import org.jobsite.jobposting.contracts.api.ComplianceResultView;
import org.jobsite.jobposting.contracts.api.ComplianceViolationView;
import org.jobsite.jobposting.contracts.api.StandardFieldView;
import org.jobsite.jobposting.domain.model.VisibilityType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** Slice S6 — Schema.org JSON-LD for BC-12 and the compliance API for BC-08 (US-37 AC2–3). */
@Tag("BC-07")
class JsonLdAndComplianceAcceptanceTest {

  private final JobPostingHarness h = new JobPostingHarness();
  private final ObjectMapper json = new ObjectMapper();

  private static final Set<String> PARTNER_REQUIRED =
      Set.of(
          "title",
          "description",
          "datePosted",
          "validThrough",
          "employmentType",
          "hiringOrganizationName",
          "url",
          "identifier");
  private static final Set<String> OPTIONAL =
      Set.of(
          "inLanguage",
          "occupationalCategory",
          "skills",
          "educationRequirements",
          "experienceMinYears",
          "experienceMaxYears",
          "baseSalaryMin",
          "baseSalaryMax",
          "salaryCurrency",
          "totalJobOpenings");

  private JsonNode jsonLdOf(JobPostingId id) throws Exception {
    String doc =
        h.reader.findSchemaOrgJsonLd(id).orElseThrow(() -> new AssertionError("no JSON-LD"));
    return json.readTree(doc);
  }

  private static List<String> texts(JsonNode node) {
    if (node.isArray()) {
      List<String> out = new java.util.ArrayList<>();
      node.forEach(n -> out.add(n.asText()));
      return out;
    }
    return List.of(node.asText());
  }

  @Test
  @DisplayName(
      "T-BC07-A17 AC-BC07-06 findSchemaOrgJsonLd on ACTIVE + PUBLIC -> Schema.org JobPosting JSON-LD (@context schema.org, @type JobPosting, title, datePosted, validThrough, employmentType per G-XQ-38 TRAINING->INTERN, hiringOrganization.name from BC-05); PRIVATE, PAUSED, DRAFT and unknown -> empty")
  void jsonLd() throws Exception {
    Emp e = h.givenEmployer();
    JobPostingId id =
        h.givenActive(e, h.details().title("Apprentice").contractType(ContractType.TRAINING));
    JobPostingId privateOne = h.givenActive(e);
    assertSuccess(
        h.bus.send(
            new ChangeVisibilityCommand(e.actor(), privateOne, VisibilityType.PRIVATE, null)));
    JobPostingId paused = h.givenActive(e);
    assertSuccess(h.bus.send(new PauseJobPostingCommand(e.actor(), paused)));
    JobPostingId draft = h.givenDraft(e);

    JsonNode doc = jsonLdOf(id);

    assertThat(doc.path("@context").asText()).contains("schema.org");
    assertThat(doc.path("@type").asText()).isEqualTo("JobPosting");
    assertThat(doc.path("title").asText()).isEqualTo("Apprentice");
    assertThat(texts(doc.path("employmentType"))).containsExactly("INTERN");
    assertThat(doc.path("validThrough").asText()).startsWith(h.view(id).deadline().toString());
    assertThat(doc.path("datePosted").asText()).startsWith("2026-11-28");
    assertThat(doc.path("hiringOrganization").path("name").asText())
        .isEqualTo(h.employerNames.findCompanyName(e.employerId()).orElseThrow());
    assertThat(doc.has("jobLocation") || doc.has("jobLocationType")).isTrue();
    assertThat(h.reader.findSchemaOrgJsonLd(privateOne)).isEmpty();
    assertThat(h.reader.findSchemaOrgJsonLd(paused)).isEmpty();
    assertThat(h.reader.findSchemaOrgJsonLd(draft)).isEmpty();
    assertThat(h.reader.findSchemaOrgJsonLd(new JobPostingId(UUID.randomUUID()))).isEmpty();
  }

  @Test
  @DisplayName(
      "AC-BC07-06 G-XQ-38 every ContractType maps to employmentType in the JSON-LD: FULL_TIME->FULL_TIME, PART_TIME->PART_TIME, TRAINING->INTERN, PROJECT_BASED->CONTRACTOR; a partner posting carries its mapped hiring organisation, url and identifier")
  void employmentTypeMappingAndPartner() throws Exception {
    Emp e = h.givenEmployer();
    Map<ContractType, String> expected =
        Map.of(
            ContractType.FULL_TIME, "FULL_TIME",
            ContractType.PART_TIME, "PART_TIME",
            ContractType.TRAINING, "INTERN",
            ContractType.PROJECT_BASED, "CONTRACTOR");
    for (Map.Entry<ContractType, String> m : expected.entrySet()) {
      JobPostingId id = h.givenActive(e, h.details().contractType(m.getKey()));
      assertThat(texts(jsonLdOf(id).path("employmentType")))
          .as(m.getKey().name())
          .containsExactly(m.getValue());
    }

    JobPostingId partner = h.givenPartnerPosting("R-1");
    JsonNode doc = jsonLdOf(partner);
    assertThat(doc.path("hiringOrganization").path("name").asText())
        .isEqualTo("Partner Trading Co");
    assertThat(doc.path("identifier").toString()).contains("R-1");
    assertThat(doc.path("url").asText()).isEqualTo("https://samplejobsite.ps/jobs/R-1");
  }

  @Test
  @DisplayName(
      "T-BC07-A18 AC-BC07-30 JobPostingSchemaCompliance.check (PARTNER_SOURCE): a partner canonical job missing url and validThrough -> compliant=false with exactly 2 violations (url, validThrough); a compliant job -> compliant=true, no violations")
  void complianceCheck() {
    Canonical c = Canonical.compliant("R-9", h.today()).url(null).validThrough(null);

    ComplianceResultView r = h.compliance.check(c.build());

    assertThat(r.compliant()).isFalse();
    assertThat(r.violations())
        .extracting(ComplianceViolationView::field)
        .containsExactlyInAnyOrder("url", "validThrough");
    assertThat(r.violations())
        .allSatisfy(v -> {
          assertThat(v.rule()).isNotBlank();
          assertThat(v.message()).isNotBlank();
        });
    ComplianceResultView ok = h.compliance.check(h.canonical("R-10"));
    assertThat(ok.compliant()).isTrue();
    assertThat(ok.violations()).isEmpty();
  }

  @Test
  @DisplayName(
      "AC-BC07-30 G-XQ-38 each PARTNER_SOURCE required field removed in turn -> exactly one violation naming that CanonicalJobPosting component; no jobLocation and no TELECOMMUTE -> not compliant; TELECOMMUTE without jobLocation -> compliant")
  void eachRequiredField() {
    Map<String, Consumer<Canonical>> removals = new java.util.LinkedHashMap<>();
    removals.put("title", c -> c.title = " ");
    removals.put("description", c -> c.description = null);
    removals.put("datePosted", c -> c.datePosted = null);
    removals.put("validThrough", c -> c.validThrough = null);
    removals.put("employmentType", c -> c.employmentType = List.of());
    removals.put("hiringOrganizationName", c -> c.hiringOrganizationName = "");
    removals.put("url", c -> c.url = null);
    removals.put("identifier", c -> c.identifier = null);

    for (Map.Entry<String, Consumer<Canonical>> removal : removals.entrySet()) {
      Canonical c = Canonical.compliant("R-11", h.today());
      removal.getValue().accept(c);
      ComplianceResultView r = h.compliance.check(c.build());
      assertThat(r.compliant()).as(removal.getKey()).isFalse();
      assertThat(r.violations())
          .as(removal.getKey())
          .extracting(ComplianceViolationView::field)
          .containsExactly(removal.getKey());
    }
    Canonical nowhere = Canonical.compliant("R-12", h.today());
    nowhere.jobLocation = null;
    assertThat(h.compliance.check(nowhere.build()).compliant()).isFalse();
    assertThat(
            h.compliance
                .check(Canonical.compliant("R-13", h.today()).telecommute().build())
                .compliant())
        .isTrue();
  }

  @Test
  @DisplayName(
      "T-BC07-A18 AC-BC07-30 P3-BC07-DEFAULTS standardSchema(): one field per CanonicalJobPosting component, property = component name (BC-08 Q-BC08-P03), Schema.org property and AR/EN descriptions present; requiredForPartner true for exactly the §7 partner set plus jobLocation (false for jobLocationType; BC-08 P3-BC08-N2 depends on it) among the listed fields; requiredForEmployer true for title, description, datePosted, validThrough, employmentType, false for hiringOrganizationName, url, identifier")
  void standardSchema() {
    List<StandardFieldView> fields = h.compliance.standardSchema().fields();
    Set<String> components =
        Arrays.stream(CanonicalJobPosting.class.getRecordComponents())
            .map(RecordComponent::getName)
            .collect(Collectors.toSet());

    assertThat(fields).extracting(StandardFieldView::property).doesNotHaveDuplicates();
    assertThat(fields.stream().map(StandardFieldView::property).collect(Collectors.toSet()))
        .isEqualTo(components);
    assertThat(fields)
        .allSatisfy(f -> {
          assertThat(f.schemaOrgProperty()).as(f.property()).isNotBlank();
          assertThat(f.descriptionEn()).as(f.property()).isNotBlank();
          assertThat(f.descriptionAr()).as(f.property()).isNotBlank();
        });
    Map<String, StandardFieldView> byName =
        fields.stream().collect(Collectors.toMap(StandardFieldView::property, f -> f));
    for (String p : PARTNER_REQUIRED) {
      assertThat(byName.get(p).requiredForPartner()).as(p).isTrue();
    }
    for (String p : OPTIONAL) {
      assertThat(byName.get(p).requiredForPartner()).as(p).isFalse();
    }
    // P3-BC08-N2 / Q-BC08-P03: BC-08 builds its location mapping group from these two flags (its
    // locked StubJobSchemaCompliance flags jobLocation required and jobLocationType optional).
    assertThat(byName.get("jobLocation").requiredForPartner()).as("jobLocation partner").isTrue();
    assertThat(byName.get("jobLocation").requiredForEmployer()).as("jobLocation employer").isTrue();
    assertThat(byName.get("jobLocationType").requiredForPartner())
        .as("jobLocationType partner")
        .isFalse();
    for (String p :
        List.of("title", "description", "datePosted", "validThrough", "employmentType")) {
      assertThat(byName.get(p).requiredForEmployer()).as(p).isTrue();
    }
    for (String p : List.of("hiringOrganizationName", "url", "identifier")) {
      assertThat(byName.get(p).requiredForEmployer()).as(p).isFalse();
    }
  }
}
