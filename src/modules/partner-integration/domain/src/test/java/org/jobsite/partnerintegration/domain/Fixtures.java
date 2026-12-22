package org.jobsite.partnerintegration.domain;

import java.net.URI;
import java.time.Instant;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.AdminId;
import org.jobsite.buildingblocks.sharedkernel.PartnerId;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.buildingblocks.sharedkernel.schemaorg.CanonicalJobPosting;
import org.jobsite.partnerintegration.domain.model.ComplianceIssue;
import org.jobsite.partnerintegration.domain.model.ComplianceOutcome;
import org.jobsite.partnerintegration.domain.model.FieldMapping;
import org.jobsite.partnerintegration.domain.model.FieldTransform;
import org.jobsite.partnerintegration.domain.model.OrganizationName;
import org.jobsite.partnerintegration.domain.model.PartnerJobSite;
import org.jobsite.partnerintegration.domain.model.RawPartnerJob;
import org.jobsite.partnerintegration.domain.model.StandardField;
import org.jobsite.partnerintegration.domain.model.StandardFieldSpec;
import org.jobsite.partnerintegration.domain.model.StandardSchema;
import org.jobsite.partnerintegration.domain.model.TechnicalContact;
import org.jobsite.partnerintegration.domain.model.WebsiteUrl;
import org.jobsite.partnerintegration.domain.port.JobSchemaCompliancePort;
import org.jobsite.partnerintegration.domain.service.PartnerJobSiteFactory;

/** Shared builders of the domain unit tests. */
final class Fixtures {

  static final Instant NOW = Instant.parse("2026-12-22T09:00:00Z");
  static final AdminId ADMIN = new AdminId(UUID.fromString("00000000-0000-4000-a000-00000000ad08"));
  static final PartnerId ID =
      new PartnerId(UUID.fromString("00000000-0000-4000-a000-000000000001"));
  static final UserAccountId USER =
      new UserAccountId(UUID.fromString("00000000-0000-4000-a000-0000000000c1"));

  static final Set<StandardField> REQUIRED =
      EnumSet.of(
          StandardField.TITLE,
          StandardField.DESCRIPTION,
          StandardField.DATE_POSTED,
          StandardField.VALID_THROUGH,
          StandardField.EMPLOYMENT_TYPE,
          StandardField.HIRING_ORGANIZATION_NAME,
          StandardField.JOB_LOCATION_GOVERNORATE,
          StandardField.URL,
          StandardField.IDENTIFIER);

  private Fixtures() {}

  static PartnerJobSite registered() {
    return registered("https://www.samplejobsite.ps/jobs");
  }

  static PartnerJobSite registered(String website) {
    Result<PartnerJobSite> r =
        new PartnerJobSiteFactory()
            .register(
                ID,
                OrganizationName.of("Sample Ltd").value(),
                WebsiteUrl.of(URI.create(website)).value(),
                TechnicalContact.of("Rami", "rami@contact.test", "+970599123456").value(),
                USER,
                NOW);
    return r.value();
  }

  static PartnerJobSite approved() {
    PartnerJobSite p = registered();
    p.setMoLRecommended(true, ADMIN);
    p.approve(ADMIN, NOW);
    p.pullEvents();
    return p;
  }

  static StandardSchema schema() {
    return new StandardSchema(
        Arrays.stream(StandardField.values())
            .map(f ->
                new StandardFieldSpec(
                    f, "schema:" + f, "en " + f, "ar " + f, REQUIRED.contains(f), "rule " + f))
            .toList());
  }

  static Set<FieldMapping> completeMappings() {
    return Set.of(
        new FieldMapping("job_id", StandardField.IDENTIFIER, null),
        new FieldMapping("title", StandardField.TITLE, null),
        new FieldMapping("details", StandardField.DESCRIPTION, null),
        new FieldMapping(
            "posted", StandardField.DATE_POSTED, new FieldTransform.DateFormat("dd/MM/yyyy")),
        new FieldMapping(
            "deadline", StandardField.VALID_THROUGH, new FieldTransform.DateFormat("dd/MM/yyyy")),
        new FieldMapping(
            "type",
            StandardField.EMPLOYMENT_TYPE,
            new FieldTransform.EnumLookup(
                Map.of("Full time", "FULL_TIME", "دوام كامل", "FULL_TIME", "تدريب", "INTERN"))),
        new FieldMapping("city", StandardField.JOB_LOCATION_GOVERNORATE, null),
        new FieldMapping("link", StandardField.URL, null));
  }

  static PartnerJobSite importReady() {
    PartnerJobSite p = approved();
    int v = p.saveDraftMapping(completeMappings(), NOW).value();
    p.activateMapping(v, schema(), NOW);
    return p;
  }

  static RawPartnerJob row(int number, String... keyValues) {
    Map<String, String> fields = new LinkedHashMap<>();
    for (int i = 0; i < keyValues.length; i += 2) {
      fields.put(keyValues[i], keyValues[i + 1]);
    }
    return new RawPartnerJob(number, fields);
  }

  static RawPartnerJob validRow() {
    return row(
        1,
        "job_id",
        "R-1",
        "title",
        "Accountant",
        "details",
        "Details",
        "posted",
        "01/12/2026",
        "deadline",
        "31/12/2026",
        "type",
        "Full time",
        "city",
        "Hebron",
        "link",
        "https://samplejobsite.ps/j/42",
        "partner_notes",
        "SECRET");
  }

  /** Programmable compliance port. */
  static final class FakePort implements JobSchemaCompliancePort {
    List<ComplianceIssue> issues = List.of();
    int calls;

    @Override
    public ComplianceOutcome check(CanonicalJobPosting job) {
      calls++;
      return new ComplianceOutcome(issues.isEmpty(), issues);
    }

    @Override
    public StandardSchema standardSchema() {
      return schema();
    }
  }
}
