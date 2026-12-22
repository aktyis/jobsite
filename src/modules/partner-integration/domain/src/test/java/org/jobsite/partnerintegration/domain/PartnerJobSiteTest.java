package org.jobsite.partnerintegration.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.partnerintegration.domain.Fixtures.ADMIN;
import static org.jobsite.partnerintegration.domain.Fixtures.NOW;
import static org.jobsite.partnerintegration.domain.Fixtures.completeMappings;
import static org.jobsite.partnerintegration.domain.Fixtures.schema;

import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jobsite.buildingblocks.domain.ErrorKind;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.PartnerId;
import org.jobsite.partnerintegration.domain.event.PartnerEvent;
import org.jobsite.partnerintegration.domain.model.FieldMapping;
import org.jobsite.partnerintegration.domain.model.FieldTransform;
import org.jobsite.partnerintegration.domain.model.MappingState;
import org.jobsite.partnerintegration.domain.model.OrganizationName;
import org.jobsite.partnerintegration.domain.model.PartnerIntegrationErrors;
import org.jobsite.partnerintegration.domain.model.PartnerJobSite;
import org.jobsite.partnerintegration.domain.model.PartnerStatus;
import org.jobsite.partnerintegration.domain.model.StandardField;
import org.jobsite.partnerintegration.domain.model.TechnicalContact;
import org.jobsite.partnerintegration.domain.model.WebsiteUrl;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class PartnerJobSiteTest {

  private static void assertCode(Result<?> r, String code, ErrorKind kind) {
    assertThat(r.isFailure()).as("expected failure %s", code).isTrue();
    assertThat(r.error().code()).isEqualTo(code);
    assertThat(r.error().kind()).isEqualTo(kind);
  }

  private static Set<FieldMapping> plus(Set<FieldMapping> base, FieldMapping extra) {
    Set<FieldMapping> s = new HashSet<>(base);
    s.add(extra);
    return s;
  }

  @Test
  @DisplayName("T-BC08-U01 register: REGISTERED, not MoL-recommended, no mappings, contact user")
  void u01Register() {
    PartnerJobSite p = Fixtures.registered();

    assertThat(p.status()).isEqualTo(PartnerStatus.REGISTERED);
    assertThat(p.isMoLRecommended()).isFalse();
    assertThat(p.mappings()).isEmpty();
    assertThat(p.contactUserAccountId()).isEqualTo(Fixtures.USER);
    assertThat(p.registeredAt()).isEqualTo(NOW);
    assertThat(p.approvedAt()).isNull();
    assertThat(p.domainEvents()).isEmpty();
    assertThat(p.version()).isZero();
  }

  @Test
  @DisplayName("T-BC08-U02 invalid registration values name the field")
  void u02Validation() {
    assertThat(OrganizationName.of(" ").error().message()).startsWith("organizationName");
    assertThat(OrganizationName.of(null).isFailure()).isTrue();
    assertThat(OrganizationName.of("x".repeat(200)).isSuccess()).isTrue();
    assertThat(OrganizationName.of("x".repeat(201)).isFailure()).isTrue();
    assertThat(WebsiteUrl.of(URI.create("relative.ps")).error().message()).startsWith("website");
    assertThat(WebsiteUrl.of(URI.create("ftp://x.ps")).isFailure()).isTrue();
    assertThat(WebsiteUrl.of(null).isFailure()).isTrue();
    assertThat(WebsiteUrl.of(URI.create("http://x.ps")).isSuccess()).isTrue();
    assertThat(TechnicalContact.of("n", " ", null).error().message()).startsWith("contactEmail");
    assertThat(TechnicalContact.of(" ", "a@b.c", null).error().message()).startsWith("contactName");
    assertThat(TechnicalContact.of("n", "no-at-sign", null).isFailure()).isTrue();
    assertThat(TechnicalContact.of("n", "a@b.c", "12345").error().message())
        .startsWith("contactPhone");
    assertThat(TechnicalContact.of("n", "a@b.c", " ").value().phone()).isNull();
    assertThat(TechnicalContact.of("n", "a@b.c", "+970599123456").isSuccess()).isTrue();
    assertThat(PartnerIntegrationErrors.validationFailed("f", "r").code())
        .isEqualTo("PARTNER_INTEGRATION_VALIDATION_FAILED");
  }

  @Test
  @DisplayName("website uniqueness key ignores case and a bare trailing slash")
  void websiteKey() {
    assertThat(WebsiteUrl.of(URI.create("https://Other-Jobs.ps/")).value().uniquenessKey())
        .isEqualTo("https://other-jobs.ps");
    assertThat(WebsiteUrl.of(URI.create("https://OTHER-JOBS.ps")).value().uniquenessKey())
        .isEqualTo("https://other-jobs.ps");
    assertThat(WebsiteUrl.of(URI.create("https://x.ps/Jobs/")).value().uniquenessKey())
        .isEqualTo("https://x.ps/jobs/");
    assertThat(WebsiteUrl.of(URI.create("https://x.ps/?a=1")).value().uniquenessKey())
        .isEqualTo("https://x.ps/?a=1");
    assertThat(WebsiteUrl.of(URI.create("https://www.Sample.ps/jobs")).value().host())
        .isEqualTo("sample.ps");
    assertThat(WebsiteUrl.of(URI.create("https://wwwx.ps")).value().host()).isEqualTo("wwwx.ps");
  }

  @Test
  @DisplayName("T-BC08-U03 approve without the MoL flag")
  void u03NotRecommended() {
    PartnerJobSite p = Fixtures.registered();

    assertCode(
        p.approve(ADMIN, NOW),
        PartnerIntegrationErrors.NOT_MOL_RECOMMENDED,
        ErrorKind.INVALID_STATE);
    assertThat(p.status()).isEqualTo(PartnerStatus.REGISTERED);
    assertThat(p.domainEvents()).isEmpty();
  }

  @Test
  @DisplayName("T-BC08-U04 approve a recommended partner: APPROVED, approvedAt, PartnerOnboarded")
  void u04Approve() {
    PartnerJobSite p = Fixtures.registered();
    p.setMoLRecommended(true, ADMIN);
    Instant later = NOW.plus(Duration.ofHours(1));

    assertThat(p.approve(ADMIN, later).isSuccess()).isTrue();

    assertThat(p.status()).isEqualTo(PartnerStatus.APPROVED);
    assertThat(p.approvedAt()).isEqualTo(later);
    assertThat(p.pullEvents())
        .containsExactly(new PartnerEvent.Onboarded(Fixtures.ID, "Sample Ltd", later));
    assertThat(p.pullEvents()).isEmpty();
  }

  @Test
  @DisplayName("T-BC08-U05 approve again, or a suspended partner, is an invalid transition")
  void u05InvalidTransition() {
    PartnerJobSite p = Fixtures.approved();

    assertCode(
        p.approve(ADMIN, NOW),
        PartnerIntegrationErrors.INVALID_TRANSITION,
        ErrorKind.INVALID_STATE);
    assertThat(p.domainEvents()).isEmpty();
    p.suspend(ADMIN, "abuse", NOW);
    assertCode(
        p.approve(ADMIN, NOW),
        PartnerIntegrationErrors.INVALID_TRANSITION,
        ErrorKind.INVALID_STATE);
  }

  @Test
  @DisplayName("T-BC08-U06 suspend needs a reason; reinstate clears it")
  void u06SuspendReinstate() {
    PartnerJobSite p = Fixtures.approved();

    assertCode(
        p.suspend(ADMIN, "", NOW), PartnerIntegrationErrors.REASON_REQUIRED, ErrorKind.VALIDATION);
    assertCode(
        p.suspend(ADMIN, null, NOW),
        PartnerIntegrationErrors.REASON_REQUIRED,
        ErrorKind.VALIDATION);
    assertThat(p.status()).isEqualTo(PartnerStatus.APPROVED);
    assertThat(p.suspend(ADMIN, " abuse ", NOW).isSuccess()).isTrue();
    assertThat(p.status()).isEqualTo(PartnerStatus.SUSPENDED);
    assertThat(p.suspensionReason()).isEqualTo("abuse");
    assertCode(
        p.suspend(ADMIN, "again", NOW),
        PartnerIntegrationErrors.INVALID_TRANSITION,
        ErrorKind.INVALID_STATE);
    assertThat(p.reinstate(ADMIN, NOW).isSuccess()).isTrue();
    assertThat(p.status()).isEqualTo(PartnerStatus.APPROVED);
    assertThat(p.suspensionReason()).isNull();
    assertCode(
        p.reinstate(ADMIN, NOW),
        PartnerIntegrationErrors.INVALID_TRANSITION,
        ErrorKind.INVALID_STATE);
    assertCode(
        Fixtures.registered().suspend(ADMIN, "x", NOW),
        PartnerIntegrationErrors.INVALID_TRANSITION,
        ErrorKind.INVALID_STATE);
  }

  @Test
  @DisplayName("T-BC08-U07 first save creates version 1 DRAFT; a second save replaces its mappings")
  void u07SaveDraft() {
    PartnerJobSite p = Fixtures.registered();
    Instant later = NOW.plusSeconds(60);

    assertThat(p.saveDraftMapping(completeMappings(), NOW).value()).isEqualTo(1);
    Set<FieldMapping> smaller = Set.of(new FieldMapping("title", StandardField.TITLE, null));
    assertThat(p.saveDraftMapping(smaller, later).value()).isEqualTo(1);

    assertThat(p.mappings()).hasSize(1);
    assertThat(p.mappings().get(0).fieldMappings()).isEqualTo(smaller);
    assertThat(p.mappings().get(0).state()).isEqualTo(MappingState.DRAFT);
    assertThat(p.mappings().get(0).savedAt()).isEqualTo(later);
  }

  @Test
  @DisplayName("T-BC08-U08 a standard field mapped twice, a blank partner field, bad transforms")
  void u08Invalid() {
    PartnerJobSite p = Fixtures.registered();

    assertCode(
        p.saveDraftMapping(
            plus(completeMappings(), new FieldMapping("headline", StandardField.TITLE, null)), NOW),
        PartnerIntegrationErrors.DUPLICATE_STANDARD_FIELD,
        ErrorKind.VALIDATION);
    for (FieldMapping bad :
        List.of(
            new FieldMapping(" ", StandardField.URL, null),
            new FieldMapping(null, StandardField.URL, null),
            new FieldMapping("x", null, null),
            new FieldMapping("x", StandardField.TITLE, new FieldTransform.DateFormat("dd/MM/yyyy")),
            new FieldMapping("x", StandardField.DATE_POSTED, new FieldTransform.DateFormat(" ")),
            new FieldMapping(
                "x", StandardField.DATE_POSTED, new FieldTransform.DateFormat("dd/MM/yyyy'")),
            new FieldMapping("x", StandardField.TITLE, new FieldTransform.SplitList("|")),
            new FieldMapping("x", StandardField.SKILLS, new FieldTransform.SplitList("")),
            new FieldMapping("x", StandardField.TITLE, new FieldTransform.EnumLookup(Map.of())),
            new FieldMapping(
                "x",
                StandardField.BASE_SALARY_MIN,
                new FieldTransform.EnumLookup(Map.of("a", "b"))))) {
      assertCode(
          p.saveDraftMapping(Set.of(bad), NOW),
          PartnerIntegrationErrors.VALIDATION_FAILED,
          ErrorKind.VALIDATION);
    }
    Set<FieldMapping> fine =
        Set.of(
            new FieldMapping("a", StandardField.SKILLS, new FieldTransform.SplitList(";")),
            new FieldMapping("b", StandardField.EMPLOYMENT_TYPE, new FieldTransform.SplitList(",")),
            new FieldMapping(
                "c", StandardField.TITLE, new FieldTransform.EnumLookup(Map.of("a", "b"))),
            new FieldMapping(
                "d", StandardField.VALID_THROUGH, new FieldTransform.DateFormat("dd/MM/yyyy")));
    assertThat(p.saveDraftMapping(fine, NOW).isSuccess()).isTrue();
    assertThat(p.mappings()).hasSize(1);
  }

  @Test
  @DisplayName("T-BC08-U09 activate with VALID_THROUGH and URL unmapped lists exactly those two")
  void u09Unmapped() {
    PartnerJobSite p = Fixtures.registered();
    Set<FieldMapping> m = new HashSet<>(completeMappings());
    m.removeIf(f ->
        f.standardField() == StandardField.VALID_THROUGH || f.standardField() == StandardField.URL);
    int v = p.saveDraftMapping(m, NOW).value();

    Result<Void> r = p.activateMapping(v, schema(), NOW);

    assertCode(r, PartnerIntegrationErrors.REQUIRED_FIELDS_UNMAPPED, ErrorKind.VALIDATION);
    assertThat(r.error().message()).endsWith("VALID_THROUGH, URL");
    assertThat(p.unmappedRequiredFields(v, schema()))
        .containsExactly(StandardField.VALID_THROUGH, StandardField.URL);
    assertThat(p.mappings().get(0).state()).isEqualTo(MappingState.DRAFT);
    assertThat(p.unmappedRequiredFields(99, schema())).isEmpty();
  }

  @Test
  @DisplayName("T-BC08-U10 activating v2 retires v1; exactly one ACTIVE; versions are never reused")
  void u10Activate() {
    PartnerJobSite p = Fixtures.registered();
    p.activateMapping(p.saveDraftMapping(completeMappings(), NOW).value(), schema(), NOW);
    Instant later = NOW.plusSeconds(5);
    int v2 = p.saveDraftMapping(completeMappings(), later).value();

    assertThat(v2).isEqualTo(2);
    assertThat(p.activateMapping(2, schema(), later).isSuccess()).isTrue();

    assertThat(p.mappings())
        .extracting(m -> m.state())
        .containsExactly(MappingState.RETIRED, MappingState.ACTIVE);
    assertThat(p.mappings().get(0).retiredAt()).isEqualTo(later);
    assertThat(p.mappings().get(1).activatedAt()).isEqualTo(later);
    assertThat(p.activeMapping().orElseThrow().version()).isEqualTo(2);
    assertThat(p.saveDraftMapping(completeMappings(), later).value()).isEqualTo(3);
  }

  @Test
  @DisplayName("T-BC08-U11 activating a RETIRED or ACTIVE version, or an unknown one")
  void u11InvalidActivation() {
    PartnerJobSite p = Fixtures.registered();
    p.activateMapping(p.saveDraftMapping(completeMappings(), NOW).value(), schema(), NOW);
    p.activateMapping(p.saveDraftMapping(completeMappings(), NOW).value(), schema(), NOW);

    assertCode(
        p.activateMapping(1, schema(), NOW),
        PartnerIntegrationErrors.INVALID_TRANSITION,
        ErrorKind.INVALID_STATE);
    assertCode(
        p.activateMapping(2, schema(), NOW),
        PartnerIntegrationErrors.INVALID_TRANSITION,
        ErrorKind.INVALID_STATE);
    assertCode(
        p.activateMapping(7, schema(), NOW),
        PartnerIntegrationErrors.MAPPING_NOT_FOUND,
        ErrorKind.NOT_FOUND);
    assertThat(p.mappings())
        .extracting(m -> m.state())
        .containsExactly(MappingState.RETIRED, MappingState.ACTIVE);
  }

  @Test
  @DisplayName("T-BC08-U12 importableMapping: REGISTERED / SUSPENDED / no ACTIVE mapping")
  void u12ImportGate() {
    PartnerJobSite registered = Fixtures.registered();
    PartnerJobSite approvedNoMapping = Fixtures.approved();
    PartnerJobSite suspended = Fixtures.importReady();
    suspended.suspend(ADMIN, "abuse", NOW);

    assertCode(
        registered.importableMapping(),
        PartnerIntegrationErrors.PARTNER_NOT_APPROVED,
        ErrorKind.INVALID_STATE);
    assertCode(
        suspended.importableMapping(),
        PartnerIntegrationErrors.PARTNER_NOT_APPROVED,
        ErrorKind.INVALID_STATE);
    assertCode(
        approvedNoMapping.importableMapping(),
        PartnerIntegrationErrors.NO_ACTIVE_MAPPING,
        ErrorKind.INVALID_STATE);
    assertThat(Fixtures.importReady().importableMapping().isSuccess()).isTrue();
  }

  @Test
  @DisplayName("restore keeps every stored attribute")
  void restore() {
    PartnerJobSite p = Fixtures.importReady();

    PartnerJobSite copy =
        PartnerJobSite.restore(
            p.id(),
            p.organizationName(),
            p.website(),
            p.technicalContact(),
            p.contactUserAccountId(),
            p.isMoLRecommended(),
            p.status(),
            p.suspensionReason(),
            p.mappings(),
            p.registeredAt(),
            p.approvedAt(),
            7L);

    assertThat(copy.version()).isEqualTo(7L);
    assertThat(copy.activeMapping()).isPresent();
    assertThat(copy.status()).isEqualTo(PartnerStatus.APPROVED);
    assertThat(copy.id()).isEqualTo(new PartnerId(Fixtures.ID.value()));
  }
}
