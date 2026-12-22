package org.jobsite.partnerintegration.integration;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.partnerintegration.application.command.ActivateDataMappingCommand;
import org.jobsite.partnerintegration.application.command.SaveDataMappingCommand;
import org.jobsite.partnerintegration.domain.model.DataMappingVersion;
import org.jobsite.partnerintegration.domain.model.FieldMapping;
import org.jobsite.partnerintegration.domain.model.FieldTransform;
import org.jobsite.partnerintegration.domain.model.PartnerJobSite;
import org.jobsite.partnerintegration.domain.model.StandardField;
import org.jobsite.partnerintegration.integration.support.PartnerIntegrationIntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Slices S1/S2/S4 — JDBC persistence of {@code PartnerJobSite} with its mapping versions (I02) and
 * the approve transaction with its outbox row (I04).
 */
class PartnerPersistenceIT extends PartnerIntegrationIntegrationTest {

  private static Set<FieldMapping> with(Set<FieldMapping> base, FieldMapping... extra) {
    Set<FieldMapping> s = new HashSet<>(base);
    s.addAll(List.of(extra));
    return s;
  }

  private JsonNode transformJson(PartnerJobSite p, int version, StandardField field)
      throws Exception {
    String json =
        jdbc.sql(
                "SELECT transform::text FROM partner_integration.field_mapping WHERE partner_id = :p"
                    + " AND version = :v AND standard_field = :f")
            .param("p", p.id().value())
            .param("v", version)
            .param("f", field.name())
            .query(String.class)
            .single();
    return objectMapper.readTree(json);
  }

  @Test
  @DisplayName(
      "T-BC08-I02 save/load a partner with 3 mapping versions (RETIRED, ACTIVE, DRAFT) incl. DateFormat, EnumLookup (Arabic keys) and SplitList transforms in jsonb: round trip equal through PartnerJobSiteRepository")
  void roundTrip() throws Exception {
    Partner p = registerPartner();
    Map<String, String> lookup = new LinkedHashMap<>();
    lookup.put("دوام كامل", "FULL_TIME");
    lookup.put("تدريب", "INTERN");
    lookup.put("Part time", "PART_TIME");
    Set<FieldMapping> v1 = standardMappings();
    Set<FieldMapping> v2 =
        with(
            standardMappings(),
            new FieldMapping("skills", StandardField.SKILLS, new FieldTransform.SplitList("|")));
    Set<FieldMapping> v3 =
        with(
            standardMappings(),
            new FieldMapping(
                "level",
                StandardField.EDUCATION_REQUIREMENTS,
                new FieldTransform.EnumLookup(lookup)),
            new FieldMapping("company", StandardField.HIRING_ORGANIZATION_NAME, null));
    activeMapping(p, v1);
    activeMapping(p, v2);
    assertSuccess(commands.send(new SaveDataMappingCommand(p.actor(), p.id(), v3)));

    PartnerJobSite loaded = repository.findById(p.id()).orElseThrow();

    assertThat(loaded.contactUserAccountId()).isEqualTo(p.user());
    List<DataMappingVersion> versions =
        loaded.mappings().stream()
            .sorted((a, b) -> Integer.compare(a.version(), b.version()))
            .toList();
    assertThat(versions).extracting(DataMappingVersion::version).containsExactly(1, 2, 3);
    assertThat(versions)
        .extracting(v -> String.valueOf(v.state()))
        .containsExactly("RETIRED", "ACTIVE", "DRAFT");
    assertThat(versions.get(0).fieldMappings()).isEqualTo(v1);
    assertThat(versions.get(1).fieldMappings()).isEqualTo(v2);
    assertThat(versions.get(2).fieldMappings()).isEqualTo(v3);

    JsonNode date = transformJson(loaded, 1, StandardField.VALID_THROUGH);
    assertThat(date.path("type").asText()).isEqualTo("DATE_FORMAT");
    assertThat(date.path("pattern").asText()).isEqualTo("dd/MM/yyyy");
    JsonNode split = transformJson(loaded, 2, StandardField.SKILLS);
    assertThat(split.path("type").asText()).isEqualTo("SPLIT_LIST");
    assertThat(split.path("separator").asText()).isEqualTo("|");
    JsonNode enumLookup = transformJson(loaded, 3, StandardField.EDUCATION_REQUIREMENTS);
    assertThat(enumLookup.path("type").asText()).isEqualTo("ENUM_LOOKUP");
    assertThat(enumLookup.path("table").path("دوام كامل").asText()).isEqualTo("FULL_TIME");
    assertThat(
            count(
                "SELECT count(*) FROM partner_integration.field_mapping WHERE partner_id = ?"
                    + " AND standard_field = 'TITLE' AND transform IS NULL",
                p.id().value()))
        .isEqualTo(3);
  }

  @Test
  @DisplayName(
      "INV-BC08-09 re-saving the draft replaces its field_mapping rows; RETIRED and ACTIVE rows are untouched")
  void draftReplaced() {
    Partner p = registerPartner();
    activeMapping(p, standardMappings());
    assertSuccess(commands.send(new SaveDataMappingCommand(p.actor(), p.id(), standardMappings())));
    Set<FieldMapping> smaller =
        Set.copyOf(
            standardMappings().stream()
                .filter(m -> m.standardField() != StandardField.URL)
                .toList());

    assertSuccess(commands.send(new SaveDataMappingCommand(p.actor(), p.id(), smaller)));

    assertThat(
            count(
                "SELECT count(*) FROM partner_integration.field_mapping WHERE partner_id = ? AND version = 2",
                p.id().value()))
        .isEqualTo(smaller.size());
    assertThat(
            count(
                "SELECT count(*) FROM partner_integration.field_mapping WHERE partner_id = ? AND version = 1",
                p.id().value()))
        .isEqualTo(standardMappings().size());
    assertThat(
            count(
                "SELECT count(*) FROM partner_integration.data_mapping_version WHERE partner_id = ?",
                p.id().value()))
        .isEqualTo(2);
  }

  @Test
  @DisplayName(
      "AC-BC08-12 activating v2 retires v1 in the same transaction: one ACTIVE row, v1 retired_at and v2 activated_at set")
  void activationRetires() {
    Partner p = registerPartner();
    activeMapping(p, standardMappings());
    int v2 =
        assertSuccess(
            commands.send(new SaveDataMappingCommand(p.actor(), p.id(), standardMappings())));

    assertSuccess(commands.send(new ActivateDataMappingCommand(p.actor(), p.id(), v2)));

    assertThat(
            jdbc.sql(
                    "SELECT version || ':' || state FROM partner_integration.data_mapping_version"
                        + " WHERE partner_id = :p ORDER BY version")
                .param("p", p.id().value())
                .query(String.class)
                .list())
        .containsExactly("1:RETIRED", "2:ACTIVE");
    assertThat(
            count(
                "SELECT count(*) FROM partner_integration.data_mapping_version WHERE partner_id = ?"
                    + " AND ((version = 1 AND retired_at IS NOT NULL) OR (version = 2 AND activated_at IS NOT NULL))",
                p.id().value()))
        .isEqualTo(2);
  }

  @Test
  @DisplayName(
      "T-BC08-I04 AC-BC08-02 approve in one transaction: status APPROVED, approved_at and the PartnerOnboarded outbox row (aggregate_type PartnerJobSite, aggregate_id = partnerId, version 1) are committed together")
  void approveCommits() {
    Partner p = registerPartner();
    assertSuccess(adminApi.setMoLRecommended(p.id(), ADMIN, true));

    assertSuccess(adminApi.approve(p.id(), ADMIN));

    assertThat(partnerColumn(p.id(), "status")).isEqualTo("APPROVED");
    assertThat(partnerColumn(p.id(), "approved_at")).isNotNull();
    assertThat(partnerColumn(p.id(), "mol_recommended")).isEqualTo(true);
    assertThat(outboxCount("PartnerOnboarded", p.id())).isOne();
    assertThat(
            count(
                "SELECT count(*) FROM partner_integration.outbox WHERE event_type = 'PartnerOnboarded'"
                    + " AND aggregate_id = ? AND aggregate_type = 'PartnerJobSite' AND event_version = 1",
                p.id().value().toString()))
        .isOne();
  }

  @Test
  @DisplayName(
      "T-BC08-I04 the outbox insert of PartnerOnboarded fails -> the approve rolls back: status still REGISTERED, approved_at null, no outbox row")
  void approveRollsBack() {
    Partner p = registerPartner();
    assertSuccess(adminApi.setMoLRecommended(p.id(), ADMIN, true));
    Runnable drop =
        failInsert(
            "outbox",
            "NEW.event_type = 'PartnerOnboarded' AND NEW.aggregate_id = '" + p.id().value() + "'");
    Result<Void> r = null;
    RuntimeException thrown = null;
    try {
      r = adminApi.approve(p.id(), ADMIN);
    } catch (RuntimeException e) {
      thrown = e;
    } finally {
      drop.run();
    }

    assertThat(thrown != null || (r != null && r.isFailure()))
        .as("approve must fail (thrown fault or Failure), was %s", r == null ? thrown : describe(r))
        .isTrue();

    assertThat(partnerColumn(p.id(), "status")).isEqualTo("REGISTERED");
    assertThat(partnerColumn(p.id(), "approved_at")).isNull();
    assertThat(outboxCount("PartnerOnboarded", p.id())).isZero();
  }

  @Test
  @DisplayName("S2 suspend stores the reason; reinstate clears it (§11 suspension_reason)")
  void suspensionReason() {
    Partner p = importReady();

    assertSuccess(adminApi.suspend(p.id(), ADMIN, "abuse reported"));
    assertThat(partnerColumn(p.id(), "status")).isEqualTo("SUSPENDED");
    assertThat(partnerColumn(p.id(), "suspension_reason")).isEqualTo("abuse reported");

    assertSuccess(adminApi.reinstate(p.id(), ADMIN));
    assertThat(partnerColumn(p.id(), "status")).isEqualTo("APPROVED");
    assertThat(partnerColumn(p.id(), "suspension_reason")).isNull();
  }
}
