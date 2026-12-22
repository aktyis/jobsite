package org.jobsite.partnerintegration.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.partnerintegration.acceptance.support.PartnerIntegrationHarness.ADMIN;
import static org.jobsite.partnerintegration.acceptance.support.PartnerIntegrationHarness.ADMIN_ACTOR;
import static org.jobsite.partnerintegration.acceptance.support.PartnerIntegrationHarness.WEBSITE;
import static org.jobsite.partnerintegration.acceptance.support.PartnerIntegrationHarness.standardMappings;
import static org.jobsite.partnerintegration.acceptance.support.PartnerIntegrationHarness.without;
import static org.jobsite.partnerintegration.acceptance.support.ResultAssertions.assertFailure;
import static org.jobsite.partnerintegration.acceptance.support.ResultAssertions.assertSuccess;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.jobsite.buildingblocks.domain.ErrorKind;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.PartnerId;
import org.jobsite.partnerintegration.acceptance.support.Codes;
import org.jobsite.partnerintegration.acceptance.support.PartnerIntegrationHarness;
import org.jobsite.partnerintegration.acceptance.support.PartnerIntegrationHarness.Partner;
import org.jobsite.partnerintegration.application.command.ActivateDataMappingCommand;
import org.jobsite.partnerintegration.application.command.SaveDataMappingCommand;
import org.jobsite.partnerintegration.application.query.DataMappingVersionView;
import org.jobsite.partnerintegration.application.query.GetDataMappingsQuery;
import org.jobsite.partnerintegration.domain.model.FieldMapping;
import org.jobsite.partnerintegration.domain.model.FieldTransform;
import org.jobsite.partnerintegration.domain.model.StandardField;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Slice S4 — SaveDataMapping, ActivateDataMapping, GetDataMappings (package §5.3, §10, AC-05,
 * AC-06, AC-12; INV-BC08-03/04/08/09/11; Q-BC08-P03, P15, P22).
 */
@Tag("BC-08")
class DataMappingAcceptanceTest {

  private final PartnerIntegrationHarness h = new PartnerIntegrationHarness();

  private static String state(DataMappingVersionView v) {
    return String.valueOf(v.state());
  }

  private DataMappingVersionView version(PartnerId id, int version) {
    return h.mappings(id).stream()
        .filter(v -> v.version() == version)
        .findFirst()
        .orElseThrow(() -> new AssertionError("no mapping version " + version));
  }

  private static Set<FieldMapping> plus(Set<FieldMapping> base, FieldMapping extra) {
    Set<FieldMapping> s = new HashSet<>(base);
    s.add(extra);
    return s;
  }

  @Test
  @DisplayName(
      "AC-BC08-05 save a DRAFT with each transform kind (DateFormat, EnumLookup, SplitList) -> version 1 DRAFT holding exactly the given field mappings")
  void saveDraftWithTransforms() {
    Partner p = h.givenRegistered(WEBSITE);
    Set<FieldMapping> mappings =
        plus(
            standardMappings(),
            new FieldMapping("skills", StandardField.SKILLS, new FieldTransform.SplitList("|")));

    int v = assertSuccess(h.saveDraft(p, p.actor(), mappings));

    assertThat(v).isEqualTo(1);
    DataMappingVersionView view = version(p.id(), 1);
    assertThat(state(view)).isEqualTo("DRAFT");
    assertThat(view.fieldMappings()).containsExactlyInAnyOrderElementsOf(mappings);
    assertThat(h.events.events()).as("SaveDataMapping publishes nothing (G-XQ-37)").isEmpty();
  }

  @Test
  @DisplayName(
      "INV-BC08-09 a second save replaces the draft's field mappings and keeps version 1 (one DRAFT at a time)")
  void secondSaveReplacesDraft() {
    Partner p = h.givenRegistered(WEBSITE);
    assertSuccess(h.saveDraft(p, p.actor(), standardMappings()));
    Set<FieldMapping> smaller = without(standardMappings(), StandardField.URL);

    assertThat(assertSuccess(h.saveDraft(p, p.actor(), smaller))).isEqualTo(1);

    List<DataMappingVersionView> all = h.mappings(p.id());
    assertThat(all).hasSize(1);
    assertThat(all.get(0).fieldMappings()).containsExactlyInAnyOrderElementsOf(smaller);
  }

  @Test
  @DisplayName(
      "INV-BC08-08 a standard field mapped twice -> PARTNER_INTEGRATION_DUPLICATE_STANDARD_FIELD (VALIDATION); no draft stored")
  void duplicateStandardField() {
    Partner p = h.givenRegistered(WEBSITE);

    assertFailure(
        h.saveDraft(
            p,
            p.actor(),
            plus(standardMappings(), new FieldMapping("headline", StandardField.TITLE, null))),
        Codes.DUPLICATE_STANDARD_FIELD,
        ErrorKind.VALIDATION);

    assertThat(h.mappings(p.id())).isEmpty();
  }

  @Test
  @DisplayName(
      "INV-BC08-08 Q-BC08-P15 invalid field mappings -> PARTNER_INTEGRATION_VALIDATION_FAILED: blank partner field, a DateFormat pattern that does not compile, DateFormat on a text field, SplitList on a date field, an empty EnumLookup table")
  void invalidMappings() {
    Partner p = h.givenRegistered(WEBSITE);
    Set<FieldMapping> base = without(standardMappings(), StandardField.TITLE);

    List<FieldMapping> invalid =
        List.of(
            new FieldMapping(" ", StandardField.TITLE, null),
            new FieldMapping(
                "title", StandardField.TITLE, new FieldTransform.DateFormat("dd/MM/yyyy")),
            new FieldMapping(
                "title", StandardField.TITLE, new FieldTransform.EnumLookup(Map.of())));
    for (FieldMapping m : invalid) {
      assertFailure(
          h.saveDraft(p, p.actor(), plus(base, m)), Codes.VALIDATION_FAILED, ErrorKind.VALIDATION);
    }
    Set<FieldMapping> noDeadline = without(standardMappings(), StandardField.VALID_THROUGH);
    assertFailure(
        h.saveDraft(
            p,
            p.actor(),
            plus(
                noDeadline,
                new FieldMapping(
                    "deadline",
                    StandardField.VALID_THROUGH,
                    new FieldTransform.DateFormat("dd/MM/yyyy'")))),
        Codes.VALIDATION_FAILED);
    assertFailure(
        h.saveDraft(
            p,
            p.actor(),
            plus(
                noDeadline,
                new FieldMapping(
                    "deadline", StandardField.VALID_THROUGH, new FieldTransform.SplitList("|")))),
        Codes.VALIDATION_FAILED);

    assertThat(h.mappings(p.id())).isEmpty();
  }

  @Test
  @DisplayName(
      "AC-BC08-06 INV-BC08-03 activate a draft missing VALID_THROUGH and URL -> PARTNER_INTEGRATION_REQUIRED_FIELDS_UNMAPPED (VALIDATION) whose message lists exactly those two (Q-BC08-P08); the draft stays DRAFT")
  void activateWithUnmappedRequired() {
    Partner p = h.givenRegistered(WEBSITE);
    int v =
        assertSuccess(
            h.saveDraft(
                p,
                p.actor(),
                without(standardMappings(), StandardField.VALID_THROUGH, StandardField.URL)));

    Result<Void> r = h.activate(p, p.actor(), v);

    assertFailure(r, Codes.REQUIRED_FIELDS_UNMAPPED, ErrorKind.VALIDATION);
    assertThat(r.error().message()).contains("VALID_THROUGH").contains("URL");
    for (StandardField f : StandardField.values()) {
      if (f != StandardField.VALID_THROUGH && f != StandardField.URL) {
        assertThat(r.error().message().split("[^A-Z_]+"))
            .as("only the missing fields")
            .doesNotContain(f.name());
      }
    }
    assertThat(state(version(p.id(), v))).isEqualTo("DRAFT");
  }

  @Test
  @DisplayName(
      "AC-BC08-06 T-BC08-U20 a draft with JOB_LOCATION_TYPE instead of JOB_LOCATION_GOVERNORATE and no HIRING_ORGANIZATION_NAME activates (location group; hiring org falls back to sourceName)")
  void activateWithLocationTypeOnly() {
    Partner p = h.givenRegistered(WEBSITE);
    Set<FieldMapping> m =
        plus(
            without(standardMappings(), StandardField.JOB_LOCATION_GOVERNORATE),
            new FieldMapping("remote", StandardField.JOB_LOCATION_TYPE, null));
    int v = assertSuccess(h.saveDraft(p, p.actor(), m));

    assertSuccess(h.activate(p, p.actor(), v));

    assertThat(state(version(p.id(), v))).isEqualTo("ACTIVE");
  }

  @Test
  @DisplayName(
      "AC-BC08-06 neither JOB_LOCATION_GOVERNORATE nor JOB_LOCATION_TYPE mapped -> REQUIRED_FIELDS_UNMAPPED")
  void activateWithoutLocation() {
    Partner p = h.givenRegistered(WEBSITE);
    int v =
        assertSuccess(
            h.saveDraft(
                p, p.actor(), without(standardMappings(), StandardField.JOB_LOCATION_GOVERNORATE)));

    assertFailure(h.activate(p, p.actor(), v), Codes.REQUIRED_FIELDS_UNMAPPED);
  }

  @Test
  @DisplayName(
      "AC-BC08-12 INV-BC08-04 activate draft v2 while v1 is ACTIVE -> v2 ACTIVE, v1 RETIRED, exactly one ACTIVE; the next draft is version 3 (never reused)")
  void activateRetiresPrevious() {
    Partner p = h.givenRegistered(WEBSITE);
    assertThat(h.givenActiveMapping(p, standardMappings())).isEqualTo(1);
    int v2 =
        assertSuccess(
            h.saveDraft(
                p,
                p.actor(),
                plus(
                    standardMappings(),
                    new FieldMapping(
                        "skills", StandardField.SKILLS, new FieldTransform.SplitList(";")))));
    assertThat(v2).isEqualTo(2);

    assertSuccess(h.activate(p, p.actor(), v2));

    assertThat(state(version(p.id(), 1))).isEqualTo("RETIRED");
    assertThat(state(version(p.id(), 2))).isEqualTo("ACTIVE");
    assertThat(h.mappings(p.id()).stream().filter(v -> state(v).equals("ACTIVE"))).hasSize(1);
    assertThat(h.details(p.id()).activeMappingVersion()).isEqualTo(2);
    assertThat(assertSuccess(h.saveDraft(p, p.actor(), standardMappings()))).isEqualTo(3);
    assertThat(h.mappings(p.id()))
        .as("GetDataMappings is ordered by version desc")
        .extracting(DataMappingVersionView::version)
        .containsExactly(3, 2, 1);
  }

  @Test
  @DisplayName(
      "§5.3 INV-BC08-09 activating a RETIRED or an ACTIVE version -> PARTNER_INTEGRATION_INVALID_TRANSITION (INVALID_STATE); an unknown version -> PARTNER_INTEGRATION_MAPPING_NOT_FOUND (NOT_FOUND)")
  void activateInvalid() {
    Partner p = h.givenRegistered(WEBSITE);
    h.givenActiveMapping(p, standardMappings());
    h.givenActiveMapping(p, standardMappings());

    assertFailure(h.activate(p, p.actor(), 1), Codes.INVALID_TRANSITION, ErrorKind.INVALID_STATE);
    assertFailure(h.activate(p, p.actor(), 2), Codes.INVALID_TRANSITION);
    assertFailure(h.activate(p, p.actor(), 9), Codes.MAPPING_NOT_FOUND, ErrorKind.NOT_FOUND);
    assertThat(state(version(p.id(), 1))).isEqualTo("RETIRED");
    assertThat(state(version(p.id(), 2))).isEqualTo("ACTIVE");
  }

  @Test
  @DisplayName(
      "T-BC08-A03 INV-BC08-11 another partner's user -> PARTNER_INTEGRATION_NOT_PARTNER_USER (FORBIDDEN) on SaveDataMapping, ActivateDataMapping and GetDataMappings; nothing changes")
  void otherPartnerUser() {
    Partner p = h.givenRegistered(WEBSITE);
    Partner other = h.givenRegistered("https://other-jobs.ps");
    int v = assertSuccess(h.saveDraft(p, p.actor(), standardMappings()));

    assertFailure(
        h.bus.send(new SaveDataMappingCommand(other.actor(), p.id(), standardMappings())),
        Codes.NOT_PARTNER_USER,
        ErrorKind.FORBIDDEN);
    assertFailure(
        h.bus.send(new ActivateDataMappingCommand(other.actor(), p.id(), v)),
        Codes.NOT_PARTNER_USER,
        ErrorKind.FORBIDDEN);
    assertFailure(
        h.bus.ask(new GetDataMappingsQuery(other.actor(), p.id())), Codes.NOT_PARTNER_USER);

    assertThat(h.mappings(p.id())).hasSize(1);
    assertThat(state(version(p.id(), v))).isEqualTo("DRAFT");
  }

  @Test
  @DisplayName(
      "INV-BC08-11 an ADMIN may save and activate a partner's mapping; unknown partner -> PARTNER_INTEGRATION_NOT_FOUND")
  void adminManages() {
    Partner p = h.givenRegistered(WEBSITE);

    int v = assertSuccess(h.saveDraft(p, ADMIN_ACTOR, standardMappings()));
    assertSuccess(h.activate(p, ADMIN_ACTOR, v));

    assertThat(state(version(p.id(), v))).isEqualTo("ACTIVE");
    PartnerId unknown = new PartnerId(UUID.fromString("00000000-0000-4000-a000-0000000dead8"));
    assertFailure(
        h.bus.send(new SaveDataMappingCommand(ADMIN_ACTOR, unknown, standardMappings())),
        Codes.NOT_FOUND,
        ErrorKind.NOT_FOUND);
    assertFailure(
        h.bus.send(new ActivateDataMappingCommand(ADMIN_ACTOR, unknown, 1)), Codes.NOT_FOUND);
    assertFailure(h.bus.ask(new GetDataMappingsQuery(ADMIN_ACTOR, unknown)), Codes.NOT_FOUND);
  }

  @Test
  @DisplayName(
      "Q-BC08-P22 mappings can be saved and activated in every partner status (REGISTERED, APPROVED, SUSPENDED); only imports are gated")
  void anyStatus() {
    Partner suspended = h.givenApproved(WEBSITE);
    assertSuccess(h.admin.suspend(suspended.id(), ADMIN, "abuse"));

    int v = assertSuccess(h.saveDraft(suspended, suspended.actor(), standardMappings()));
    assertSuccess(h.activate(suspended, suspended.actor(), v));

    assertThat(state(version(suspended.id(), v))).isEqualTo("ACTIVE");
  }
}
