package org.jobsite.partnerintegration.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.jobsite.buildingblocks.sharedkernel.schemaorg.CanonicalJobPosting;
import org.jobsite.jobposting.contracts.api.ComplianceResultView;
import org.jobsite.jobposting.contracts.api.ComplianceViolationView;
import org.jobsite.jobposting.contracts.api.JobPostingSchemaCompliance;
import org.jobsite.jobposting.contracts.api.StandardFieldView;
import org.jobsite.jobposting.contracts.api.StandardJobSchemaView;
import org.jobsite.partnerintegration.domain.model.ComplianceIssue;
import org.jobsite.partnerintegration.domain.model.ComplianceOutcome;
import org.jobsite.partnerintegration.domain.model.StandardField;
import org.jobsite.partnerintegration.domain.model.StandardFieldSpec;
import org.jobsite.partnerintegration.infrastructure.adapter.JobSchemaComplianceAdapter;
import org.jobsite.partnerintegration.integration.support.StubJobSchemaCompliance;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * T-BC08-A14 — {@code JobSchemaComplianceAdapter} against a hand-written fake of the frozen BC-07
 * contract {@code JobPostingSchemaCompliance} (slice plan S3; BC-07 not built, re-tested in Phase
 * 4). Plain adapter test, no database. Q-BC08-P03: {@code jobLocation} maps to {@code
 * JOB_LOCATION_GOVERNORATE} plus a derived {@code JOB_LOCATION_LOCALITY}; every other property maps
 * by name; an unknown property fails at startup.
 */
@Tag("BC-08")
class JobSchemaComplianceAdapterTest {

  /** Programmable BC-07 fake. */
  private static final class FakeBc07 implements JobPostingSchemaCompliance {
    ComplianceResultView result = new ComplianceResultView(true, List.of());
    List<StandardFieldView> fields = new StubJobSchemaCompliance().standardSchema().fields();

    @Override
    public ComplianceResultView check(CanonicalJobPosting job) {
      return result;
    }

    @Override
    public StandardJobSchemaView standardSchema() {
      return new StandardJobSchemaView(fields);
    }
  }

  private static final CanonicalJobPosting JOB =
      new CanonicalJobPosting(
          "Accountant",
          "Details",
          null,
          null,
          null,
          List.of("FULL_TIME"),
          null,
          null,
          null,
          null,
          List.of(),
          null,
          null,
          null,
          null,
          null,
          null,
          null,
          null,
          "R-1");

  private static StandardField fieldOf(String property) {
    return StandardField.valueOf(
        property.replaceAll("([a-z])([A-Z])", "$1_$2").toUpperCase(Locale.ROOT));
  }

  @Test
  @DisplayName(
      "T-BC08-A14 a BC-07 verdict with 2 ComplianceViolationViews -> ComplianceOutcome(false, 2 issues) with field, rule and message unchanged; a compliant verdict -> ComplianceOutcome(true, [])")
  void mapsVerdict() {
    FakeBc07 bc07 = new FakeBc07();
    JobSchemaComplianceAdapter adapter = new JobSchemaComplianceAdapter(bc07);
    bc07.result =
        new ComplianceResultView(
            false,
            List.of(
                new ComplianceViolationView("validThrough", "AFTER_DATE_POSTED", "too early"),
                new ComplianceViolationView("employmentType", "SCHEMA_ORG_VALUE", "unknown type")));

    ComplianceOutcome outcome = adapter.check(JOB);

    assertThat(outcome)
        .isEqualTo(
            new ComplianceOutcome(
                false,
                List.of(
                    new ComplianceIssue("validThrough", "AFTER_DATE_POSTED", "too early"),
                    new ComplianceIssue("employmentType", "SCHEMA_ORG_VALUE", "unknown type"))));

    bc07.result = new ComplianceResultView(true, List.of());
    assertThat(adapter.check(JOB)).isEqualTo(new ComplianceOutcome(true, List.of()));
  }

  @Test
  @DisplayName(
      "T-BC08-A14 Q-BC08-P03 standardSchema() maps all 20 BC-07 properties to the 21 StandardFields: by name with property, descriptions, requiredForPartner and rule unchanged; jobLocation -> JOB_LOCATION_GOVERNORATE (addressRegion) + derived JOB_LOCATION_LOCALITY (addressLocality, not required, AR/EN descriptions)")
  void mapsSchema() {
    JobSchemaComplianceAdapter adapter = new JobSchemaComplianceAdapter(new FakeBc07());

    List<StandardFieldSpec> specs = adapter.standardSchema().fields();

    Map<StandardField, StandardFieldSpec> byField = new EnumMap<>(StandardField.class);
    for (StandardFieldSpec s : specs) {
      assertThat(byField.put(s.field(), s)).as("%s listed once", s.field()).isNull();
    }
    assertThat(byField.keySet()).containsExactlyInAnyOrder(StandardField.values());
    for (String p : StubJobSchemaCompliance.PROPERTIES) {
      StandardField f =
          p.equals("jobLocation") ? StandardField.JOB_LOCATION_GOVERNORATE : fieldOf(p);
      StandardFieldSpec s = byField.get(f);
      assertThat(s.descriptionEn()).as(p).isEqualTo(StubJobSchemaCompliance.descriptionEn(p));
      assertThat(s.descriptionAr()).as(p).isEqualTo(StubJobSchemaCompliance.descriptionAr(p));
      assertThat(s.validationRule()).as(p).isEqualTo(StubJobSchemaCompliance.validationRule(p));
      assertThat(s.requiredForPartner())
          .as(p)
          .isEqualTo(StubJobSchemaCompliance.REQUIRED_FOR_PARTNER.contains(p));
      if (!p.equals("jobLocation")) {
        assertThat(s.schemaOrgProperty())
            .as(p)
            .isEqualTo(StubJobSchemaCompliance.schemaOrgProperty(p));
      }
    }
    assertThat(byField.get(StandardField.JOB_LOCATION_GOVERNORATE).schemaOrgProperty())
        .isEqualTo("jobLocation.address.addressRegion");
    StandardFieldSpec locality = byField.get(StandardField.JOB_LOCATION_LOCALITY);
    assertThat(locality.schemaOrgProperty()).isEqualTo("jobLocation.address.addressLocality");
    assertThat(locality.requiredForPartner()).isFalse();
    assertThat(locality.descriptionEn()).isNotBlank();
    assertThat(locality.descriptionAr()).isNotBlank();
  }

  @Test
  @DisplayName(
      "T-BC08-A14 App. C-3 a BC-07 property without a StandardField -> IllegalStateException (startup failure)")
  void unknownPropertyFails() {
    FakeBc07 bc07 = new FakeBc07();
    List<StandardFieldView> fields = new ArrayList<>(bc07.fields);
    fields.add(
        new StandardFieldView("remoteAllowed", "remoteAllowed", "en", "ar", false, false, null));
    bc07.fields = fields;

    assertThatThrownBy(() -> new JobSchemaComplianceAdapter(bc07).standardSchema())
        .isInstanceOf(IllegalStateException.class);
  }
}
