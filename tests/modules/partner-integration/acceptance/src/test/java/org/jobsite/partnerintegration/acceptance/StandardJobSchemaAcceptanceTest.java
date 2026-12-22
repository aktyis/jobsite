package org.jobsite.partnerintegration.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.partnerintegration.acceptance.support.ResultAssertions.assertSuccess;

import java.util.EnumSet;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.partnerintegration.acceptance.support.FakeJobSchemaCompliancePort;
import org.jobsite.partnerintegration.acceptance.support.FakeOnboardingGuideLink;
import org.jobsite.partnerintegration.acceptance.support.PartnerIntegrationHarness;
import org.jobsite.partnerintegration.application.query.GetStandardJobSchemaQuery;
import org.jobsite.partnerintegration.application.query.StandardJobSchemaView;
import org.jobsite.partnerintegration.domain.model.StandardField;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Slice S3 — GetStandardJobSchema with the JobSchemaCompliancePort and OnboardingGuideLink fakes
 * (package §10, AC-03, AC-04; Q-BC08-P03, Q-BC08-P19).
 */
@Tag("BC-08")
class StandardJobSchemaAcceptanceTest {

  /** Required for activation per INV-BC08-03 (HIRING_ORGANIZATION_NAME exempt). */
  private static final Set<StandardField> REQUIRED =
      EnumSet.of(
          StandardField.TITLE,
          StandardField.DESCRIPTION,
          StandardField.DATE_POSTED,
          StandardField.VALID_THROUGH,
          StandardField.EMPLOYMENT_TYPE,
          StandardField.URL,
          StandardField.IDENTIFIER);

  /** Neither flagged nor part of the location group. */
  private static final Set<StandardField> OPTIONAL =
      EnumSet.complementOf(
          EnumSet.of(
              StandardField.TITLE,
              StandardField.DESCRIPTION,
              StandardField.DATE_POSTED,
              StandardField.VALID_THROUGH,
              StandardField.EMPLOYMENT_TYPE,
              StandardField.URL,
              StandardField.IDENTIFIER,
              StandardField.JOB_LOCATION_GOVERNORATE,
              StandardField.JOB_LOCATION_TYPE));

  private final PartnerIntegrationHarness h = new PartnerIntegrationHarness();

  private StandardJobSchemaView schema(Language lang) {
    return assertSuccess(h.bus.ask(new GetStandardJobSchemaQuery(lang)));
  }

  @Test
  @DisplayName(
      "T-BC08-A09 AC-BC08-03 AC-BC08-04 GetStandardJobSchema(AR): every StandardField exactly once with its schema.org property, Arabic description, required flag and validation rule; onboardingGuideUrl from OnboardingGuideLink")
  void arabic() {
    StandardJobSchemaView view = schema(Language.AR);

    Map<StandardField, Integer> seen = new HashMap<>();
    for (var f : view.fields()) {
      seen.merge(f.field(), 1, Integer::sum);
      assertThat(f.schemaOrgProperty())
          .as("%s", f.field())
          .isEqualTo(FakeJobSchemaCompliancePort.schemaOrgProperty(f.field()));
      assertThat(f.description())
          .as("%s", f.field())
          .isEqualTo(FakeJobSchemaCompliancePort.descriptionAr(f.field()));
      assertThat(f.validationRule())
          .as("%s", f.field())
          .isEqualTo(FakeJobSchemaCompliancePort.validationRule(f.field()));
      if (REQUIRED.contains(f.field())) {
        assertThat(f.required()).as("%s required", f.field()).isTrue();
      }
      if (OPTIONAL.contains(f.field())) {
        assertThat(f.required()).as("%s optional", f.field()).isFalse();
      }
    }
    assertThat(seen.keySet()).containsExactlyInAnyOrder(StandardField.values());
    assertThat(seen.values()).allMatch(n -> n == 1);
    assertThat(view.fields()).hasSize(21);
    assertThat(view.onboardingGuideUrl()).isEqualTo(FakeOnboardingGuideLink.GUIDE_AR);
  }

  @Test
  @DisplayName(
      "AC-BC08-04 GetStandardJobSchema(EN): the same 21 fields with the English descriptions and the English guide URL")
  void english() {
    StandardJobSchemaView view = schema(Language.EN);

    assertThat(view.fields()).hasSize(21);
    for (var f : view.fields()) {
      assertThat(f.description()).isEqualTo(FakeJobSchemaCompliancePort.descriptionEn(f.field()));
    }
    assertThat(view.onboardingGuideUrl()).isEqualTo(FakeOnboardingGuideLink.GUIDE_EN);
  }

  @Test
  @DisplayName(
      "Q-BC08-P03 G-XQ-38 HIRING_ORGANIZATION_NAME is shown as not required (it falls back to sourceName) although BC-07 flags it")
  void hiringOrganizationNotRequired() {
    int found = 0;
    for (var f : schema(Language.EN).fields()) {
      if (f.field() == StandardField.HIRING_ORGANIZATION_NAME) {
        found++;
        assertThat(f.required()).isFalse();
      }
    }
    assertThat(found).isOne();
  }

  @Test
  @DisplayName(
      "T-BC08-A09 the onboarding guide is not visible (BC-06 empty) -> onboardingGuideUrl null, the schema is still returned")
  void guideMissing() {
    h.guide.clear();

    StandardJobSchemaView view = schema(Language.AR);

    assertThat(view.onboardingGuideUrl()).isNull();
    assertThat(view.fields()).hasSize(21);
  }
}
